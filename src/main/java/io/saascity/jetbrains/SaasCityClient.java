package io.saascity.jetbrains;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * HTTP client and report formatter for SaaSCity MCP and Maker API v1.
 */
public final class SaasCityClient {
    public static final String BASE_URL = "https://saascity.io";
    public static final String MCP_ENDPOINT = BASE_URL + "/api/mcp";
    public static final String MAKER_LISTINGS_ENDPOINT = BASE_URL + "/api/maker/v1/listings?limit=50";
    private static final String USER_AGENT = "saascity-jetbrains/1.0.0";
    private static final String MCP_VERSION = "2025-11-25";

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    public static final class ReportPayload {
        public final String title;
        public final String html;
        public final String markdown;

        public ReportPayload(String title, String html, String markdown) {
            this.title = title;
            this.html = html;
            this.markdown = markdown;
        }
    }

    private SaasCityClient() {
    }

    public static String detectProjectHomepage(String basePath) {
        if (basePath == null || basePath.isBlank()) {
            return "";
        }
        try {
            Path pkgFile = Path.of(basePath, "package.json");
            if (Files.isRegularFile(pkgFile)) {
                String raw = Files.readString(pkgFile, StandardCharsets.UTF_8);
                Map<String, Object> pkg = JsonMini.asMap(JsonMini.parse(raw));
                String homepage = JsonMini.getString(pkg, "homepage");
                if (homepage != null && !homepage.isBlank()) {
                    return homepage.trim();
                }
            }
        } catch (Exception ignored) {
            // Ignore unreadable package.json
        }
        return "";
    }

    public static ReportPayload checkLaunchReadiness(String targetUrl) throws IOException, InterruptedException {
        String argsJson = "{\"url\":" + JsonMini.quote(targetUrl.trim()) + "}";
        Map<String, Object> result = callMcp("check_launch_readiness", argsJson);
        return formatReadinessReport(result, targetUrl.trim());
    }

    public static ReportPayload recommendDirectories(String productType, boolean freeOnly) throws IOException, InterruptedException {
        String argsJson = "{\"product_type\":" + JsonMini.quote(productType) + ",\"free_only\":" + (freeOnly ? "true" : "false") + "}";
        Map<String, Object> result = callMcp("recommend_launch_directories", argsJson);
        return formatDirectoriesReport(result, productType, freeOnly);
    }

    public static ReportPayload fetchListings(String apiKey) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(MAKER_LISTINGS_ENDPOINT))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .header("X-Api-Key", apiKey.trim())
                .GET()
                .build();

        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Map<String, Object> parsed = JsonMini.asMap(JsonMini.parse(res.body()));
        if (res.statusCode() == 401) {
            throw new IOException("Invalid or revoked Maker API key. Create a key at https://saascity.io/dashboard/settings/api.");
        }
        if (res.statusCode() == 429) {
            throw new IOException("Rate limit reached (60 requests/min). Please retry shortly.");
        }
        if (res.statusCode() < 200 || res.statusCode() >= 300 || parsed == null) {
            Object rawErr = parsed == null ? null : parsed.get("error");
            if (rawErr instanceof String) {
                throw new IOException(rawErr + " (HTTP " + res.statusCode() + ")");
            }
            Map<String, Object> err = JsonMini.asMap(rawErr);
            String msg = JsonMini.getString(err, "message");
            throw new IOException(msg != null ? msg : "HTTP " + res.statusCode() + " from SaaSCity Maker API.");
        }
        return formatListingsReport(parsed);
    }

    private static Map<String, Object> callMcp(String toolName, String argsJson) throws IOException, InterruptedException {
        String payload = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":"
                + JsonMini.quote(toolName) + ",\"arguments\":" + argsJson + "}}";

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(MCP_ENDPOINT))
                .timeout(Duration.ofSeconds(25))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("MCP-Protocol-Version", MCP_VERSION)
                .header("User-Agent", USER_AGENT)
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Map<String, Object> rpc = JsonMini.asMap(JsonMini.parse(res.body()));
        if (rpc == null) {
            throw new IOException("Unexpected response from SaaSCity MCP (HTTP " + res.statusCode() + ").");
        }
        Object rawErr = rpc.get("error");
        if (rawErr instanceof String) {
            throw new IOException(rawErr + " (HTTP " + res.statusCode() + ")");
        }
        Map<String, Object> error = JsonMini.asMap(rawErr);
        if (error != null) {
            String msg = JsonMini.getString(error, "message");
            throw new IOException(msg != null ? msg : "SaaSCity MCP error (HTTP " + res.statusCode() + ").");
        }
        Map<String, Object> result = JsonMini.asMap(rpc.get("result"));
        if (result == null) {
            throw new IOException("Empty result from SaaSCity MCP.");
        }
        if (JsonMini.getBool(result, "isError", false)) {
            throw new IOException(extractTextContent(result, "SaaSCity MCP tool returned an error."));
        }
        return result;
    }

    private static String extractTextContent(Map<String, Object> result, String fallback) {
        List<Object> content = JsonMini.asList(result.get("content"));
        if (content != null) {
            for (Object item : content) {
                Map<String, Object> block = JsonMini.asMap(item);
                if ("text".equals(JsonMini.getString(block, "type"))) {
                    String text = JsonMini.getString(block, "text");
                    if (text != null && !text.isBlank()) {
                        return text;
                    }
                }
            }
        }
        return fallback;
    }

    public static ReportPayload formatReadinessReport(Map<String, Object> result, String fallbackUrl) {
        Map<String, Object> s = JsonMini.asMap(result.get("structuredContent"));
        String plainText = extractTextContent(result, "No report returned.");
        if (s == null || JsonMini.asList(s.get("checks")) == null) {
            String md = "# SaaSCity Launch Readiness\n\n" + plainText + "\n";
            String html = wrapHtml("SaaSCity Launch Readiness", "<h2>SaaSCity Launch Readiness</h2><pre>" + escapeHtml(plainText) + "</pre>");
            return new ReportPayload("SaaSCity Launch Readiness", html, md);
        }

        String finalUrl = nonBlank(JsonMini.getString(s, "finalUrl"), nonBlank(JsonMini.getString(s, "url"), fallbackUrl));
        int score = JsonMini.getInt(s, "score", 0);
        String verdictKey = nonBlank(JsonMini.getString(s, "verdict"), "almost_ready");
        String verdictLabel = "ready".equals(verdictKey) ? "Ready to launch"
                : "not_ready".equals(verdictKey) ? "Not ready" : "Almost ready";
        int httpStatus = JsonMini.getInt(s, "httpStatus", 0);
        int responseMs = JsonMini.getInt(s, "responseMs", 0);
        boolean badge = JsonMini.getBool(s, "saascityBadge", false);

        List<Map<String, Object>> checks = new ArrayList<>();
        for (Object item : JsonMini.asList(s.get("checks"))) {
            Map<String, Object> m = JsonMini.asMap(item);
            if (m != null) {
                checks.add(m);
            }
        }
        checks.sort(Comparator.comparingInt(c -> statusRank(JsonMini.getString(c, "status"))));

        StringBuilder md = new StringBuilder();
        md.append("# SaaSCity Launch Readiness: ").append(finalUrl).append("\n\n");
        md.append("- **Score:** ").append(score).append("/100\n");
        md.append("- **Verdict:** ").append(verdictLabel).append("\n");
        if (httpStatus > 0) {
            md.append("- **HTTP Status:** ").append(httpStatus).append(" (").append(responseMs).append(" ms)\n");
        }
        md.append("- **SaaSCity Badge Detected:** ").append(badge ? "Yes" : "No").append("\n\n");
        md.append("| Status | Check | Finding & Fix |\n| --- | --- | --- |\n");

        StringBuilder rows = new StringBuilder();
        for (Map<String, Object> c : checks) {
            String st = nonBlank(JsonMini.getString(c, "status"), "warn");
            String badgeText = st.toUpperCase();
            String label = nonBlank(JsonMini.getString(c, "label"), nonBlank(JsonMini.getString(c, "id"), "Check"));
            String detail = nonBlank(JsonMini.getString(c, "detail"), "");
            md.append("| **").append(badgeText).append("** | ")
                    .append(escapePipe(label)).append(" | ")
                    .append(escapePipe(detail)).append(" |\n");

            String color = "pass".equals(st) ? "#2ea043" : "fail".equals(st) ? "#d1242f" : "#9a6700";
            rows.append("<tr>")
                    .append("<td><b style='color:").append(color).append(";'>").append(escapeHtml(badgeText)).append("</b></td>")
                    .append("<td><b>").append(escapeHtml(label)).append("</b></td>")
                    .append("<td>").append(escapeHtml(detail)).append("</td>")
                    .append("</tr>");
        }

        StringBuilder body = new StringBuilder();
        body.append("<h2>SaaSCity Launch Readiness &mdash; ").append(score).append("/100 (").append(escapeHtml(verdictLabel)).append(")</h2>");
        body.append("<p><b>Target:</b> ").append(escapeHtml(finalUrl));
        if (httpStatus > 0) {
            body.append(" &nbsp;&middot;&nbsp; <b>HTTP ").append(httpStatus).append("</b> (").append(responseMs).append(" ms)");
        }
        body.append("</p>");
        body.append("<table width='100%' cellspacing='0' cellpadding='6' border='1'>")
                .append("<tr><th align='left' width='80'>Status</th><th align='left' width='190'>Check</th><th align='left'>Finding &amp; Fix</th></tr>")
                .append(rows)
                .append("</table>");
        body.append("<p style='margin-top:12px;'>Ready to launch? Submit at <a href='https://saascity.io/submit'>https://saascity.io/submit</a>.</p>");

        return new ReportPayload(
                "SaaSCity Launch Readiness (" + score + "/100)",
                wrapHtml("SaaSCity Launch Readiness", body.toString()),
                md.toString()
        );
    }

    public static ReportPayload formatDirectoriesReport(Map<String, Object> result, String productType, boolean freeOnly) {
        Map<String, Object> s = JsonMini.asMap(result.get("structuredContent"));
        String plainText = extractTextContent(result, "No directories returned.");
        if (s == null || JsonMini.asList(s.get("groups")) == null) {
            String md = "# Recommended Launch Directories\n\n" + plainText + "\n";
            String html = wrapHtml("Recommended Launch Directories", "<h2>Recommended Launch Directories</h2><pre>" + escapeHtml(plainText) + "</pre>");
            return new ReportPayload("Recommended Launch Directories", html, md);
        }

        StringBuilder md = new StringBuilder();
        md.append("# Recommended Launch Directories (").append(productType)
                .append(freeOnly ? ", free/freemium only" : "").append(")\n\n");

        StringBuilder body = new StringBuilder();
        body.append("<h2>Recommended Launch Directories (").append(escapeHtml(productType))
                .append(freeOnly ? " &middot; free/freemium" : "").append(")</h2>");

        for (Object gObj : JsonMini.asList(s.get("groups"))) {
            Map<String, Object> group = JsonMini.asMap(gObj);
            if (group == null) {
                continue;
            }
            String label = nonBlank(JsonMini.getString(group, "label"), "Directories");
            String advice = nonBlank(JsonMini.getString(group, "advice"), "");
            md.append("## ").append(label).append("\n\n");
            if (!advice.isEmpty()) {
                md.append(advice).append("\n\n");
            }
            md.append("| Directory | DR | Link | Pricing | Submit | Notes |\n| --- | --- | --- | --- | --- | --- |\n");

            body.append("<h3>").append(escapeHtml(label)).append("</h3>");
            if (!advice.isEmpty()) {
                body.append("<p>").append(escapeHtml(advice)).append("</p>");
            }
            body.append("<table width='100%' cellspacing='0' cellpadding='5' border='1'>")
                    .append("<tr><th align='left'>Directory</th><th align='left'>DR</th><th align='left'>Link</th><th align='left'>Pricing</th><th align='left'>Verdict</th><th align='left'>Submit</th></tr>");

            List<Object> dirs = JsonMini.asList(group.get("directories"));
            if (dirs != null) {
                for (Object dObj : dirs) {
                    Map<String, Object> dir = JsonMini.asMap(dObj);
                    if (dir == null) {
                        continue;
                    }
                    String name = nonBlank(JsonMini.getString(dir, "name"), nonBlank(JsonMini.getString(dir, "domain"), "Directory"));
                    String domain = nonBlank(JsonMini.getString(dir, "domain"), "");
                    int dr = JsonMini.getInt(dir, "dr", -1);
                    String drStr = dr >= 0 ? String.valueOf(dr) : "-";
                    String linkType = nonBlank(JsonMini.getString(dir, "linkType"), nonBlank(JsonMini.getString(dir, "link_type"), "unknown"));
                    String pricing = nonBlank(JsonMini.getString(dir, "pricing"), "unknown");
                    String note = nonBlank(JsonMini.getString(dir, "verdict"), nonBlank(JsonMini.getString(dir, "note"), ""));
                    String rawSubmit = nonBlank(JsonMini.getString(dir, "submitUrl"),
                            nonBlank(JsonMini.getString(dir, "submit_url"), domain.isEmpty() ? "" : "https://" + domain));
                    String safeSubmit = safeHttpsUrl(rawSubmit, false);

                    md.append("| **").append(escapePipe(name)).append("** | ")
                            .append(drStr).append(" | ")
                            .append(escapePipe(linkType)).append(" | ")
                            .append(escapePipe(pricing)).append(" | ")
                            .append(safeSubmit != null ? "[Open](" + safeSubmit + ")" : escapePipe(domain)).append(" | ")
                            .append(escapePipe(note)).append(" |\n");

                    body.append("<tr>")
                            .append("<td><b>").append(escapeHtml(name)).append("</b><br/><small>").append(escapeHtml(domain)).append("</small></td>")
                            .append("<td><b>").append(escapeHtml(drStr)).append("</b></td>")
                            .append("<td>").append(escapeHtml(linkType)).append("</td>")
                            .append("<td>").append(escapeHtml(pricing)).append("</td>")
                            .append("<td>").append(escapeHtml(note)).append("</td>")
                            .append("<td>").append(safeSubmit != null ? "<a href='" + escapeHtml(safeSubmit) + "'>Open</a>" : "").append("</td>")
                            .append("</tr>");
                }
            }
            md.append("\n");
            body.append("</table>");
        }

        return new ReportPayload(
                "SaaSCity Recommended Directories (" + productType + ")",
                wrapHtml("Recommended Launch Directories", body.toString()),
                md.toString()
        );
    }

    public static ReportPayload formatListingsReport(Map<String, Object> response) {
        List<Object> items = JsonMini.asList(response.get("listings"));
        StringBuilder md = new StringBuilder("# My SaaSCity Listings\n\n");
        StringBuilder body = new StringBuilder("<h2>My SaaSCity Listings</h2>");

        if (items == null || items.isEmpty()) {
            md.append("No listings found on this account yet. Submit your product at https://saascity.io/submit.\n");
            body.append("<p>No listings found on this account yet. Submit your product at <a href='https://saascity.io/submit'>https://saascity.io/submit</a>.</p>");
            return new ReportPayload("SaaSCity Listings", wrapHtml("SaaSCity Listings", body.toString()), md.toString());
        }

        md.append("| Listing | Status | Upvotes | Points | Launch Week | Link Type |\n| --- | --- | --- | --- | --- | --- |\n");
        body.append("<table width='100%' cellspacing='0' cellpadding='6' border='1'>")
                .append("<tr><th align='left'>Listing</th><th align='left'>Status</th><th align='left'>Upvotes</th><th align='left'>Points</th><th align='left'>Launch Week</th><th align='left'>Link Type</th></tr>");

        for (Object obj : items) {
            Map<String, Object> l = JsonMini.asMap(obj);
            if (l == null) {
                continue;
            }
            String title = nonBlank(JsonMini.getString(l, "title"), nonBlank(JsonMini.getString(l, "slug"), "Untitled"));
            String state = nonBlank(JsonMini.getString(l, "state"), nonBlank(JsonMini.getString(l, "status"), "unknown"));
            int upvotes = JsonMini.getInt(l, "upvotes", 0);
            int points = JsonMini.getInt(l, "points", 0);
            String week = nonBlank(JsonMini.getString(l, "launch_week"), "Unscheduled");
            String linkType = nonBlank(JsonMini.getString(l, "backlink_type"), "nofollow");
            String safeUrl = safeHttpsUrl(JsonMini.getString(l, "url"), true);

            md.append("| **").append(escapePipe(title)).append("** | ")
                    .append(escapePipe(state)).append(" | ")
                    .append(upvotes).append(" | ")
                    .append(points).append(" | ")
                    .append(escapePipe(week)).append(" | ")
                    .append(escapePipe(linkType)).append(" |\n");

            body.append("<tr>")
                    .append("<td>").append(safeUrl != null ? "<a href='" + escapeHtml(safeUrl) + "'><b>" + escapeHtml(title) + "</b></a>" : "<b>" + escapeHtml(title) + "</b>").append("</td>")
                    .append("<td>").append(escapeHtml(state)).append("</td>")
                    .append("<td>").append(upvotes).append("</td>")
                    .append("<td>").append(points).append("</td>")
                    .append("<td>").append(escapeHtml(week)).append("</td>")
                    .append("<td>").append(escapeHtml(linkType)).append("</td>")
                    .append("</tr>");
        }
        body.append("</table>");
        return new ReportPayload("SaaSCity Listings (" + items.size() + ")", wrapHtml("SaaSCity Listings", body.toString()), md.toString());
    }

    public static String safeHttpsUrl(String raw, boolean requireSaasCity) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(raw.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
                return null;
            }
            String host = uri.getHost().toLowerCase();
            if (requireSaasCity && !host.equals("saascity.io") && !host.endsWith(".saascity.io")) {
                return null;
            }
            return uri.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static String escapePipe(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("|", "\\|").replace("\r", " ").replace("\n", " ");
    }

    private static String nonBlank(String val, String fallback) {
        return (val != null && !val.isBlank()) ? val : fallback;
    }

    private static int statusRank(String status) {
        if ("fail".equals(status)) {
            return 0;
        }
        if ("warn".equals(status)) {
            return 1;
        }
        return 2;
    }

    private static String wrapHtml(String title, String body) {
        return "<html><head><meta charset='UTF-8'/><title>" + escapeHtml(title) + "</title>"
                + "<style>body{font-family:sans-serif;padding:12px;line-height:1.45;}table{border-collapse:collapse;margin-top:8px;}th,td{padding:6px 8px;border:1px solid #88888844;}</style>"
                + "</head><body>" + body + "</body></html>";
    }

    public static void main(String[] args) {
        if (args.length > 0 && "--self-test".equals(args[0])) {
            String mock = "{\"structuredContent\":{\"url\":\"https://saascity.io\",\"finalUrl\":\"https://saascity.io/\",\"httpStatus\":200,\"responseMs\":95,\"score\":96,\"verdict\":\"ready\",\"saascityBadge\":true,\"checks\":[{\"id\":\"https\",\"label\":\"HTTPS\",\"status\":\"pass\",\"detail\":\"Served over HTTPS\"},{\"id\":\"og\",\"label\":\"Open Graph image\",\"status\":\"warn\",\"detail\":\"Check dimensions\"}]},\"content\":[{\"type\":\"text\",\"text\":\"Ready\"}]}";
            Map<String, Object> parsed = JsonMini.asMap(JsonMini.parse(mock));
            ReportPayload report = formatReadinessReport(parsed, "https://saascity.io");
            if (!report.markdown.contains("96/100") || !report.html.contains("Ready to launch")) {
                throw new AssertionError("Self-test failed on readiness report formatting");
            }
            System.out.println("SaasCityClient self-test passed.");
        }
    }
}
