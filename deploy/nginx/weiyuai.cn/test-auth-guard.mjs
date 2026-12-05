import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { mkdtempSync, mkdirSync, readFileSync, writeFileSync, copyFileSync, rmSync } from "node:fs";
import http from "node:http";
import https from "node:https";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const source = dirname(fileURLToPath(import.meta.url));
const fixture = mkdtempSync(join(tmpdir(), "bytedesk-nginx-auth-"));
const name = `bytedesk-nginx-auth-${process.pid}`;
const image = process.env.BYTEDESK_TEST_NGINX_IMAGE || "nginx:stable-alpine";
let started = false;
const command = (program, args) => execFileSync(program, args, { encoding: "utf8", stdio: ["ignore", "pipe", "pipe"] }).trim();

function request(port, path, { secure = false, method = "POST", ip = "198.51.100.10", host = "api.weiyuai.cn", headers = {} } = {}) {
    return new Promise((resolve, reject) => {
        const client = secure ? https : http;
        const req = client.request({
            hostname: "127.0.0.1", port, path, method,
            rejectUnauthorized: false, // Generated certificate, isolated fixture only.
            headers: { Host: host, "X-Test-Remote": ip, ...headers },
        }, (res) => {
            let body = "";
            res.on("data", (chunk) => { body += chunk; });
            res.on("end", () => resolve({ status: res.statusCode, headers: res.headers, body }));
        });
        req.on("upgrade", (res, socket) => {
            socket.destroy();
            resolve({ status: res.statusCode, headers: res.headers, body: "" });
        });
        req.on("error", reject);
        req.setTimeout(5000, () => req.destroy(new Error("Fixture request timed out")));
        req.end();
    });
}

try {
    mkdirSync(join(fixture, "sites-enabled"));
    writeFileSync(join(fixture, "fastcgi_params"),
        command("docker", ["run", "--rm", "--entrypoint", "cat", image, "/etc/nginx/fastcgi_params"]));
    for (const file of ["weiyuai_cn_api_80.conf", "weiyuai_cn_api_443.conf", "ip_unified_80.conf",
        "weiyuai_cn_wechat_80.conf", "weiyuai_cn_wechat_443.conf"]) {
        copyFileSync(join(source, "sites-available", file), join(fixture, "sites-enabled", file));
    }
    command("openssl", ["req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "1",
        "-subj", "/CN=api.weiyuai.cn", "-keyout", join(fixture, "privkey.pem"),
        "-out", join(fixture, "fullchain.pem")]);
    // Adapt OS/module paths only; all application locations, guards and limits are the real files.
    let main = readFileSync(join(source, "nginx.conf"), "utf8")
        .replace("user www-data;", "user nginx;")
        .replace(/^load_module modules\/ngx_stream_module\.so;$/m, "")
        .replace("include /etc/nginx/conf.d/*.conf;", "include /fixtures/backend.conf;")
        .replace("include /etc/nginx/sites-enabled/*;", "include /fixtures/sites-enabled/*;")
        .replace("http {", "http {\nset_real_ip_from 0.0.0.0/0;\nreal_ip_header X-Test-Remote;");
    writeFileSync(join(fixture, "nginx.conf"), main);
    writeFileSync(join(fixture, "backend.conf"), `
server {
    listen 9003;
    location ~ ^/(voice/ws|stomp) {
        add_header Upgrade websocket always;
        add_header Connection upgrade always;
        return 101;
    }
    location / {
        default_type application/json;
        return 200 '{"xff":"$http_x_forwarded_for","real":"$http_x_real_ip","forwarded":"$http_forwarded","proxy":"$http_proxy_client_ip","wl":"$http_wl_proxy_client_ip","client":"$http_http_client_ip","httpxff":"$http_http_x_forwarded_for","proto":"$http_x_forwarded_proto"}';
    }
}
server {
    listen 9885;
    location /websocket {
        add_header Upgrade websocket always;
        add_header Connection upgrade always;
        return 101;
    }
}
`);
    command("docker", ["run", "--detach", "--name", name,
        "-p", "127.0.0.1::80", "-p", "127.0.0.1::443",
        "-v", `${fixture}:/fixtures:ro`,
        "-v", `${source}/snippets:/etc/nginx/snippets:ro`,
        "-v", `${fixture}:/etc/letsencrypt/live/weiyuai.cn:ro`,
        "--entrypoint", "sh", image, "-c",
        "mkdir -p /var/www/html/nginx/cache/webserver && nginx -t -c /fixtures/nginx.conf && exec nginx -c /fixtures/nginx.conf -g 'daemon off;'"]);
    started = true;
    const container = JSON.parse(command("docker", ["inspect", name]))[0];
    const port = Number(container.NetworkSettings.Ports?.["80/tcp"]?.[0]?.HostPort);
    const tlsPort = Number(container.NetworkSettings.Ports?.["443/tcp"]?.[0]?.HostPort);
    assert.ok(port && tlsPort, "nginx container did not publish its ports; see container logs");
    let ready = false;
    let readinessDetail = "";
    for (let i = 0; i < 100; i++) {
        try {
            const response = await request(port, "/probe", { method: "GET" });
            readinessDetail = `${response.status}: ${response.body}`;
            ready = response.status === 200;
            if (ready) break;
        } catch (error) { readinessDetail = error.message; }
        await new Promise((resolve) => setTimeout(resolve, 100));
    }
    assert.ok(ready, `nginx did not become ready: ${readinessDetail}`);
    assert.equal(command("docker", ["inspect", "--format", "{{.State.Running}}", name]), "true");
    console.log("PASS: nginx -t and HTTP readiness");

    for (const [targetPort, secure, host] of [[port, false, "api.weiyuai.cn"], [tlsPort, true, "api.weiyuai.cn"],
        [port, false, "127.0.0.1"], [port, false, "wechat.weiyuai.cn"], [tlsPort, true, "wechat.weiyuai.cn"]]) {
        const result = await request(targetPort, "/api/probe", { secure, host, method: "GET",
            headers: { "X-Forwarded-For": "203.0.113.99", "X-Real-IP": "203.0.113.99",
                Forwarded: "for=203.0.113.99", "Proxy-Client-IP": "203.0.113.99",
                "WL-Proxy-Client-IP": "203.0.113.99", HTTP_CLIENT_IP: "203.0.113.99",
                HTTP_X_FORWARDED_FOR: "203.0.113.99" } });
        assert.equal(result.status, 200);
        assert.deepEqual(JSON.parse(result.body), { xff: "198.51.100.10", real: "198.51.100.10",
            forwarded: "", proxy: "", wl: "", client: "", httpxff: "", proto: secure ? "https" : "http" });
        assert.equal((await request(targetPort, "/api/probe", { secure, host, method: "GET", ip: "18.182.116.103" })).status, 403);
    }
    console.log("PASS: forwarding-header cleanup and deny rule on API/WeChat HTTP/HTTPS and IP entry points");

    const statuses = [];
    for (let i = 0; i < 10; i++) {
        statuses.push((await request(port, "/auth/v1/login/mobile", {
            headers: { "X-Forwarded-For": `203.0.113.${i + 1}` },
        })).status);
    }
    assert.deepEqual(statuses, [200, 200, 200, 200, 200, 200, 429, 429, 429, 429]);
    for (const [targetPort, secure, host] of [[tlsPort, true, "api.weiyuai.cn"], [port, false, "127.0.0.1"],
        [port, false, "wechat.weiyuai.cn"], [tlsPort, true, "wechat.weiyuai.cn"]]) {
        const result = await request(targetPort, "/auth/v1/login/email/", {
            secure, host, headers: { Origin: "https://weiyuai.cn" },
        });
        assert.equal(result.status, 429);
        assert.equal(JSON.parse(result.body).code, 429);
        assert.equal(result.headers["access-control-allow-origin"], "https://weiyuai.cn");
    }
    assert.equal((await request(port, "/auth/v1/login", { method: "OPTIONS" })).status, 200);
    assert.equal((await request(port, "/api/probe", { method: "GET" })).status, 200);
    const sends = [];
    for (let i = 0; i < 4; i++) sends.push((await request(port, "/auth/v1/send/mobile")).status);
    assert.deepEqual(sends, [200, 200, 200, 429]);
    assert.equal((await request(tlsPort, "/auth/v1/send/email", { secure: true, host: "wechat.weiyuai.cn" })).status, 429);
    assert.equal((await request(port, "/auth/v1/login/mobile", { ip: "198.51.100.11" })).status, 200);
    console.log("PASS: exact burst thresholds, forged-XFF resistance, shared zones, independent send budget and preflight");

    for (const path of ["/voice/ws", "/websocket", "/stomp"]) {
        assert.equal((await request(tlsPort, path, { secure: true, method: "GET",
            headers: { Connection: "Upgrade", Upgrade: "websocket" } })).status, 101);
    }
    for (const path of ["/websocket", "/stomp"]) {
        assert.equal((await request(tlsPort, path, { secure: true, host: "wechat.weiyuai.cn", method: "GET",
            headers: { Connection: "Upgrade", Upgrade: "websocket" } })).status, 101);
    }
    console.log("PASS: WebSocket upgrades preserved");
    await new Promise((resolve) => setTimeout(resolve, 6100));
    assert.equal((await request(port, "/auth/v1/login/mobile")).status, 200);
    const logs = command("docker", ["exec", name, "cat", "/var/log/nginx/bytedesk_access.log"]);
    assert.match(logs, /429 .*upstream_status=- .*limit=REJECTED/);
    console.log("PASS: login budget recovery and rejected requests never reach the upstream");
} catch (error) {
    if (started) execFileSync("docker", ["logs", name], { stdio: "inherit" });
    throw error;
} finally {
    if (started) command("docker", ["rm", "--force", name]);
    rmSync(fixture, { recursive: true, force: true });
}
