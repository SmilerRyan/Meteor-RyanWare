package smilerryan.ryanware.modules_standard.chat.ollama;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import smilerryan.ryanware.modules_standard.Settings;

public class Ollama {

    public static final String OLLAMA_DEFAULT_URL = "http://localhost:11434";
    public static final String OPENAI_DEFAULT_URL = "https://api.openai.com/v1";
    public static final String PLAINTEXT_DEFAULT_URL = "http://localhost:8080";
    public static final String LUMO_URL = "https://lumo.proton.me/api/ai/v1/chat/completions";
    public static final String LUMO_MODEL = "lumo-max";
    public static final String LUMO_APP_VERSION = "web-lumo@2.0.4.1";
    public static final String LUMO_LOCALE = "en_US";

    public static class Request {
        private volatile HttpURLConnection connection;
        private volatile boolean cancelled = false;

        public void setConnection(HttpURLConnection connection) {
            this.connection = connection;

            if (cancelled && connection != null) {
                connection.disconnect();
            }
        }

        public void cancel() {
            cancelled = true;

            HttpURLConnection conn = connection;

            if (conn != null) {
                conn.disconnect();
            }
        }

        public boolean isCancelled() {
            return cancelled;
        }
    }

    private static String escapeJson(String s) {
        if (s == null) {return "";}
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);

            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }

        return sb.toString();
    }

    private static String readStringValue(String text, int valueStartIndex) {
        StringBuilder contentBuilder = new StringBuilder();

        for (int i = valueStartIndex; i < text.length(); i++) {
            char ch = text.charAt(i);

            if (ch == '\\') {
                if (i + 1 >= text.length()) {
                    break;
                }

                char next = text.charAt(++i);

                switch (next) {
                    case '"': contentBuilder.append('"'); break;
                    case '\\': contentBuilder.append('\\'); break;
                    case '/': contentBuilder.append('/'); break;
                    case 'n': contentBuilder.append('\n'); break;
                    case 'r': contentBuilder.append('\r'); break;
                    case 't': contentBuilder.append('\t'); break;
                    case 'b': contentBuilder.append('\b'); break;
                    case 'f': contentBuilder.append('\f'); break;
                    case 'u':
                        if (i + 4 < text.length()) {
                            try {
                                int code = Integer.parseInt(text.substring(i + 1, i + 5), 16);
                                contentBuilder.append((char) code);
                                i += 4;
                            } catch (NumberFormatException e) {
                                contentBuilder.append('u');
                            }
                        } else {
                            contentBuilder.append('u');
                        }
                        break;
                    default:
                        contentBuilder.append(next);
                        break;
                }
            } else if (ch == '"') {
                break;
            } else {
                contentBuilder.append(ch);
            }
        }

        return contentBuilder.toString();
    }

    private static String extractJsonContent(String line) {
        int contentStartIndex = line.indexOf("\"content\":\"");
        if (contentStartIndex == -1) {
            return null;
        }

        contentStartIndex += 11;
        return readStringValue(line, contentStartIndex);
    }

    private static String extractDeltaContent(String line) {
        int choicesIndex = line.indexOf("\"choices\"");
        if (choicesIndex == -1) {
            return null;
        }

        int deltaIndex = line.indexOf("\"delta\"", choicesIndex);
        if (deltaIndex == -1) {
            return null;
        }

        int contentStartIndex = line.indexOf("\"content\":\"", deltaIndex);
        if (contentStartIndex == -1) {
            return null;
        }

        contentStartIndex += 11;
        return readStringValue(line, contentStartIndex);
    }

    private static String cleanThinkingTags(String response) {
        return response
            .replaceAll("(?i)<think>.*?</think>", "")
            .replaceAll("(?i)\\\\u003c/?think\\\\u003e", "")
            .replaceAll("(?i)<think>|</think>", "")
            .trim();
    }

    private static String stripTrailingSlash(String url) {
        String result = url == null ? "" : url.trim();

        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }

        return result;
    }

    private static String ollamaEndpoint(String url) {
        String base = stripTrailingSlash(url);

        if (base.isEmpty()) {
            base = OLLAMA_DEFAULT_URL;
        }

        if (base.endsWith("/api/chat")) {
            return base;
        }

        return base + "/api/chat";
    }

    private static String openAiEndpoint(String url) {
        String base = stripTrailingSlash(url);

        if (base.isEmpty()) {
            base = OPENAI_DEFAULT_URL;
        }

        if (base.endsWith("/chat/completions")) {
            return base;
        }

        if (base.endsWith("/v1")) {
            return base + "/chat/completions";
        }

        return base + "/v1/chat/completions";
    }

    private static String defaultUrl(Settings.AiProvider provider) {
        if (provider == null) {
            return OLLAMA_DEFAULT_URL;
        }

        switch (provider) {
            case OPENAI:
                return OPENAI_DEFAULT_URL;
            case LUMO_MAX_ANONYMOUS:
                return LUMO_URL;
            case PLAINTEXT:
                return PLAINTEXT_DEFAULT_URL;
            case OLLAMA:
            default:
                return OLLAMA_DEFAULT_URL;
        }
    }

    private static void setAuthorization(HttpURLConnection conn, String apiKey) {
        if (apiKey != null && !apiKey.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
        }
    }

    private static String readAll(InputStream stream) {
        if (stream == null) {
            return "";
        }

        try (InputStream in = stream) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static void reportHttpError(
        Module specificModule,
        Request request,
        HttpURLConnection conn,
        int responseCode
    ) {
        if (request.isCancelled()) {
            return;
        }

        String body = "";

        try {
            body = readAll(conn.getErrorStream()).trim();
        } catch (Exception ignored) {
            body = "";
        }

        if (body.length() > 200) {
            body = body.substring(0, 200);
        }

        String message = "AI query failed: HTTP " + responseCode;

        if (!body.isEmpty()) {
            message += " " + body;
        }

        specificModule.error(message);
    }

    public static String queryOllama(
        String baseUrl,
        String modelName,
        String prompt,
        Module specificModule
    ) {
        return queryOllama(
            baseUrl,
            modelName,
            prompt,
            specificModule,
            new Request()
        );
    }

    public static String queryOllama(
        String baseUrl,
        String modelName,
        String prompt,
        Module specificModule,
        Request request
    ) {
        Settings settings = Modules.get() == null ? null : Modules.get().get(Settings.class);

        Settings.AiProvider provider = settings == null
            ? Settings.AiProvider.OLLAMA
            : settings.s_AI_Provider.get();

        if (provider == null) {
            provider = Settings.AiProvider.OLLAMA;
        }

        String url = baseUrl == null ? "" : baseUrl.trim();
        String apiKey = "";

        switch (provider) {
            case OPENAI:
                if (url.isEmpty()) {
                    url = settings == null
                        ? OPENAI_DEFAULT_URL
                        : settings.s_AI_OpenAI_Url.get().trim();
                }
                apiKey = settings == null ? "" : settings.s_AI_OpenAI_ApiKey.get();
                break;
            case LUMO_MAX_ANONYMOUS:
                url = LUMO_URL;
                apiKey = "";
                break;
            case PLAINTEXT:
                if (url.isEmpty()) {
                    url = settings == null
                        ? PLAINTEXT_DEFAULT_URL
                        : settings.s_AI_Plaintext_Url.get().trim();
                }
                apiKey = settings == null ? "" : settings.s_AI_Plaintext_ApiKey.get();
                break;
            case OLLAMA:
            default:
                if (url.isEmpty()) {
                    url = settings == null
                        ? OLLAMA_DEFAULT_URL
                        : settings.s_AI_Ollama_Url.get().trim();
                }
                apiKey = settings == null ? "" : settings.s_AI_Ollama_ApiKey.get();
                break;
        }

        if (url.isEmpty()) {
            url = defaultUrl(provider);
        }

        switch (provider) {
            case OPENAI:
                return queryOpenAi(url, modelName, prompt, apiKey, specificModule, request);
            case LUMO_MAX_ANONYMOUS:
                return queryLumo(url, prompt, apiKey, specificModule, request);
            case PLAINTEXT:
                return queryPlaintext(url, prompt, apiKey, specificModule, request);
            case OLLAMA:
            default:
                return queryOllamaNative(url, modelName, prompt, apiKey, specificModule, request);
        }
    }

    private static String queryOllamaNative(
        String url,
        String modelName,
        String prompt,
        String apiKey,
        Module specificModule,
        Request request
    ) {
        HttpURLConnection conn = null;

        try {
            if (request.isCancelled()) {
                return "";
            }

            URL targetUrl = new URL(ollamaEndpoint(url));

            conn = (HttpURLConnection) targetUrl.openConnection();

            request.setConnection(conn);

            if (request.isCancelled()) {
                conn.disconnect();
                return "";
            }

            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty(
                "Content-Type",
                "application/json"
            );
            setAuthorization(conn, apiKey);

            String json = String.format(
                "{\"model\":\"%s\",\"messages\":[{\"role\":\"system\",\"content\":\"%s\"},{\"role\":\"user\",\"content\":\"%s\"}],\"stream\":false}",
                escapeJson(modelName),
                escapeJson(prompt),
                escapeJson(prompt)
            );

            try (OutputStream os = conn.getOutputStream()) {
                if (request.isCancelled()) {
                    return "";
                }

                os.write(json.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }

            if (request.isCancelled()) {
                return "";
            }

            int responseCode = conn.getResponseCode();

            if (request.isCancelled()) {
                return "";
            }

            if (responseCode < 200 || responseCode >= 300) {
                reportHttpError(specificModule, request, conn, responseCode);
                return null;
            }

            StringBuilder response = new StringBuilder();

            try (
                BufferedReader br = new BufferedReader(
                    new InputStreamReader(
                        conn.getInputStream(),
                        StandardCharsets.UTF_8
                    )
                )
            ) {
                String line;

                while ((line = br.readLine()) != null) {

                    /*
                     * Check cancellation on every response line.
                     */
                    if (request.isCancelled()) {
                        return "";
                    }

                    String content = extractJsonContent(line);

                    if (content != null) {
                        response.append(content);
                    }
                }
            }

            if (request.isCancelled()) {
                return "";
            }

            return cleanThinkingTags(response.toString());

        } catch (Exception e) {

            /*
             * disconnect() normally causes an exception when
             * cancelling a blocked HTTP request. That's expected.
             */
            if (request.isCancelled()) {
                return "";
            }

            specificModule.error(
                "AI query failed: " + e.getMessage()
            );

            return null;

        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String queryOpenAi(
        String url,
        String modelName,
        String prompt,
        String apiKey,
        Module specificModule,
        Request request
    ) {
        HttpURLConnection conn = null;

        try {
            if (request.isCancelled()) {
                return "";
            }

            URL targetUrl = new URL(openAiEndpoint(url));

            conn = (HttpURLConnection) targetUrl.openConnection();

            request.setConnection(conn);

            if (request.isCancelled()) {
                conn.disconnect();
                return "";
            }

            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            setAuthorization(conn, apiKey);

            String json = String.format(
                "{\"model\":\"%s\",\"messages\":[{\"role\":\"system\",\"content\":\"%s\"},{\"role\":\"user\",\"content\":\"%s\"}],\"stream\":false}",
                escapeJson(modelName),
                escapeJson(prompt),
                escapeJson(prompt)
            );

            try (OutputStream os = conn.getOutputStream()) {
                if (request.isCancelled()) {
                    return "";
                }

                os.write(json.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }

            if (request.isCancelled()) {
                return "";
            }

            int responseCode = conn.getResponseCode();

            if (request.isCancelled()) {
                return "";
            }

            if (responseCode < 200 || responseCode >= 300) {
                reportHttpError(specificModule, request, conn, responseCode);
                return null;
            }

            String body = readAll(conn.getInputStream());

            if (request.isCancelled()) {
                return "";
            }

            int contentStartIndex = body.indexOf("\"content\":\"");

            if (contentStartIndex == -1) {
                contentStartIndex = body.indexOf("\"content\": \"");
                if (contentStartIndex != -1) {
                    contentStartIndex += 12;
                }
            } else {
                contentStartIndex += 11;
            }

            String content = contentStartIndex == -1
                ? ""
                : readStringValue(body, contentStartIndex);

            return cleanThinkingTags(content);

        } catch (Exception e) {
            if (request.isCancelled()) {
                return "";
            }

            specificModule.error(
                "AI query failed: " + e.getMessage()
            );

            return null;

        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String queryLumo(
        String url,
        String prompt,
        String apiKey,
        Module specificModule,
        Request request
    ) {
        HttpURLConnection conn = null;

        try {
            if (request.isCancelled()) {
                return "";
            }

            URL targetUrl = new URL(url);

            conn = (HttpURLConnection) targetUrl.openConnection();

            request.setConnection(conn);

            if (request.isCancelled()) {
                conn.disconnect();
                return "";
            }

            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/vnd.protonmail.v1+json");
            conn.setRequestProperty("X-PM-Appversion", LUMO_APP_VERSION);
            conn.setRequestProperty("X-PM-Locale", LUMO_LOCALE);

            String json = String.format(
                "{\"model\":\"%s\",\"messages\":[{\"role\":\"user\",\"content\":\"%s\"}],\"stream\":true,\"stream_options\":{\"include_usage\":false},\"lumo\":{\"client_type\":\"frontend\",\"target\":\"message\"}}",
                LUMO_MODEL,
                escapeJson(prompt)
            );

            try (OutputStream os = conn.getOutputStream()) {
                if (request.isCancelled()) {
                    return "";
                }

                os.write(json.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }

            if (request.isCancelled()) {
                return "";
            }

            int responseCode = conn.getResponseCode();

            if (request.isCancelled()) {
                return "";
            }

            if (responseCode < 200 || responseCode >= 300) {
                reportHttpError(specificModule, request, conn, responseCode);
                return null;
            }

            StringBuilder response = new StringBuilder();

            try (
                BufferedReader br = new BufferedReader(
                    new InputStreamReader(
                        conn.getInputStream(),
                        StandardCharsets.UTF_8
                    )
                )
            ) {
                String line;

                while ((line = br.readLine()) != null) {
                    if (request.isCancelled()) {
                        return "";
                    }

                    String trimmed = line.trim();

                    if (!trimmed.startsWith("data:")) {
                        continue;
                    }

                    String data = trimmed.substring(5).trim();

                    if (data.isEmpty() || data.equals("[DONE]")) {
                        if (data.equals("[DONE]")) {
                            break;
                        }
                        continue;
                    }

                    String delta = extractDeltaContent(data);

                    if (delta != null) {
                        response.append(delta);
                    }
                }
            }

            if (request.isCancelled()) {
                return "";
            }

            return cleanThinkingTags(response.toString());

        } catch (Exception e) {
            if (request.isCancelled()) {
                return "";
            }

            specificModule.error(
                "AI query failed: " + e.getMessage()
            );

            return null;

        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String queryPlaintext(
        String url,
        String prompt,
        String apiKey,
        Module specificModule,
        Request request
    ) {
        HttpURLConnection conn = null;

        try {
            if (request.isCancelled()) {
                return "";
            }

            URL targetUrl = new URL(url);

            conn = (HttpURLConnection) targetUrl.openConnection();

            request.setConnection(conn);

            if (request.isCancelled()) {
                conn.disconnect();
                return "";
            }

            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
            setAuthorization(conn, apiKey);

            try (OutputStream os = conn.getOutputStream()) {
                if (request.isCancelled()) {
                    return "";
                }

                os.write(prompt.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }

            if (request.isCancelled()) {
                return "";
            }

            int responseCode = conn.getResponseCode();

            if (request.isCancelled()) {
                return "";
            }

            if (responseCode < 200 || responseCode >= 300) {
                reportHttpError(specificModule, request, conn, responseCode);
                return null;
            }

            String body = readAll(conn.getInputStream());

            if (request.isCancelled()) {
                return "";
            }

            return body.trim();

        } catch (Exception e) {
            if (request.isCancelled()) {
                return "";
            }

            specificModule.error(
                "AI query failed: " + e.getMessage()
            );

            return null;

        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

}
