package com.bytedesk.call.esl;

import java.util.Set;

public interface EslUserExtensionResolver {
    Set<String> findExtensions(String userUid);
}
