/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-07
 * @Description: Parse MySQL-dump INSERT rows of bytedesk_core_city into typed values,
 *               so the same script can be imported on PostgreSQL/H2/KingBase.
 */
package com.bytedesk.core.city.sql;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.springframework.core.io.Resource;

/**
 * Extracts the VALUES tuples of {@code INSERT INTO `bytedesk_core_city` (...) VALUES (...)} statements.
 * Non-value statements (DDL, SET, LOCK TABLES, comments) are ignored, which makes a MySQL dump
 * importable on databases that do not understand those statements.
 */
public final class CitySqlDumpParser {

    /** Number of columns in the dump's INSERT statement. */
    public static final int COLUMN_COUNT = 19;

    private static final String INSERT_PREFIX = "INSERT INTO `bytedesk_core_city`";
    private static final DateTimeFormatter DATETIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss[.SSSSSS]");

    private CitySqlDumpParser() {
    }

    /**
     * Stream parsed rows to the consumer without materializing the whole dump in memory.
     */
    public static void forEachRow(Resource script, Consumer<Object[]> rowConsumer) throws IOException {
        try (InputStream input = script.getInputStream();
                BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            List<Object[]> batch = new ArrayList<>(1000);
            String line;
            boolean inValues = false;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.startsWith(INSERT_PREFIX)) {
                    inValues = true;
                    continue;
                }
                if (!inValues) {
                    continue;
                }
                if (trimmed.startsWith("(")) {
                    String tuple = trimmed.endsWith(",") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
                    if (tuple.endsWith(";")) {
                        tuple = tuple.substring(0, tuple.length() - 1);
                    }
                    batch.add(parseTuple(tuple));
                    if (batch.size() >= 1000) {
                        batch.forEach(rowConsumer);
                        batch.clear();
                    }
                    continue;
                }
                if (trimmed.endsWith(";")) {
                    // statement finished
                    inValues = false;
                }
            }
            batch.forEach(rowConsumer);
        }
    }

    public static Object[] parseTuple(String tuple) {
        List<Object> values = new ArrayList<>(COLUMN_COUNT);
        int index = 0;
        int length = tuple.length();
        while (index < length) {
            index = skipWhitespace(tuple, index);
            if (index >= length) {
                break;
            }
            char current = tuple.charAt(index);
            if (current == ',') {
                index++;
                continue;
            }
            if (current == '\'') {
                int end = findClosingQuote(tuple, index + 1);
                values.add(unescape(tuple.substring(index + 1, end)));
                index = end + 1;
            } else if (current == 'N' && tuple.startsWith("NULL", index)) {
                values.add(null);
                index += 4;
            } else if (current == 'b' && tuple.startsWith("b'", index)) {
                // MySQL bit literal: b'0' -> false, b'1' -> true
                values.add(tuple.charAt(index + 2) == '1');
                index += 4;
            } else if (current == '-' || (current >= '0' && current <= '9')) {
                int end = index;
                while (end < length && (Character.isDigit(tuple.charAt(end)) || tuple.charAt(end) == '-'
                        || tuple.charAt(end) == '.')) {
                    end++;
                }
                String number = tuple.substring(index, end);
                values.add(number.indexOf('.') >= 0 ? (Object) Double.valueOf(number) : (Object) Long.valueOf(number));
                index = end;
            } else if (current == '(' || current == ')') {
                // tuple delimiters
                index++;
            } else {
                throw new IllegalArgumentException("unexpected character '" + current + "' in city sql tuple");
            }
        }
        if (values.size() != COLUMN_COUNT) {
            throw new IllegalArgumentException(
                    "city sql tuple has " + values.size() + " values, expected " + COLUMN_COUNT);
        }
        return values.toArray();
    }

    private static int skipWhitespace(String text, int index) {
        while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
            index++;
        }
        return index;
    }

    private static int findClosingQuote(String text, int start) {
        for (int i = start; i < text.length(); i++) {
            if (text.charAt(i) == '\\') {
                // MySQL backslash escape (\' or \\): skip the escaped character
                i++;
                continue;
            }
            if (text.charAt(i) == '\'') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '\'') {
                    // doubled quote is an escaped quote, not the end of the literal
                    i++;
                    continue;
                }
                return i;
            }
        }
        throw new IllegalArgumentException("unterminated string literal in city sql tuple");
    }

    /**
     * Resolve MySQL string escapes: {@code ''} and {@code \'} become a single quote,
     * {@code \\} becomes a backslash. The bundled dump has none, so this is a no-op for it.
     */
    private static String unescape(String raw) {
        if (raw.indexOf('\'') < 0 && raw.indexOf('\\') < 0) {
            return raw;
        }
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                out.append(raw.charAt(++i));
            } else if (c == '\'' && i + 1 < raw.length() && raw.charAt(i + 1) == '\'') {
                out.append('\'');
                i++;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Convert a dump row into JDBC parameters ordered as the INSERT column list:
     * id, created_at, is_deleted, level_type, platform_type, uuid, updated_at, user_uid, version,
     * cap, code, is_hot, lat, lng, name, is_open, parent_id, pinyin, by_type.
     */
    public static Object[] toJdbcArguments(Object[] row) {
        Object[] args = new Object[COLUMN_COUNT];
        for (int i = 0; i < COLUMN_COUNT; i++) {
            Object value = row[i];
            if (value instanceof String text) {
                if (i == 1 || i == 6) {
                    args[i] = Timestamp.valueOf(LocalDateTime.parse(text, DATETIME_FORMATTER));
                    continue;
                }
                if (i == 0 || i == 8 || i == 16) {
                    args[i] = Long.valueOf(text);
                    continue;
                }
            }
            args[i] = value;
        }
        return args;
    }
}
