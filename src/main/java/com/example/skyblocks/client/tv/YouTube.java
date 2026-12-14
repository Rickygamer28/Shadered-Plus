package com.example.skyblocks.client.tv;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;

/**
 * Finds where a YouTube video's picture and sound can be read from, asking YouTube's own player service as its apps
 * do (no extra libraries). Tries a couple of the apps, as one may be refused for a video another may play.
 */
final class YouTube {
    /** Where its picture and sound can be read from, best first (the next tried when one is refused). */
    record Streams(java.util.List<String> video, java.util.List<String> audio, String title, boolean live, String userAgent, String author, String thumbnail,
                   long seconds) {}

    private record Client(String name, int id, String version, String userAgent, String extra) {}

    // (as yt-dlp does: visionOS first - since August 2026 YouTube refuses Android VR's downloads; it needs no script run)
    private static final Client[] CLIENTS = {
            new Client("VISIONOS", 101, "1.02",
                    "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
                    "\"deviceMake\":\"Apple\",\"deviceModel\":\"RealityDevice17,1\",\"osName\":\"visionOS\",\"osVersion\":\"26.5.23O471\","
                            + "\"userAgent\":\"Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15\""),
            new Client("ANDROID_VR", 28, "1.65.10",
                    "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                    "\"deviceMake\":\"Oculus\",\"deviceModel\":\"Quest 3\",\"androidSdkVersion\":32,\"osName\":\"Android\",\"osVersion\":\"12L\""),
            new Client("IOS", 5, "20.10.4", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                    "\"deviceMake\":\"Apple\",\"deviceModel\":\"iPhone16,2\",\"osName\":\"iPhone\",\"osVersion\":\"18.3.2.22D82\""),
    };

    private static final Pattern ID = Pattern.compile(
            "^(?:https?://)?(?:www\\.|m\\.|music\\.)?(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|live/|embed/|v/)|youtu\\.be/)([A-Za-z0-9_-]{11})");

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();

    /** The video's id, if it's a YouTube link. */
    @Nullable
    static String id(String link) {
        Matcher m = ID.matcher(link.trim());
        return m.find() ? m.group(1) : null;
    }

    /** A link with the user agent to read it with (YouTube's links only work read as the app that asked for them). */
    static final String UA_TAG = "#shadered-ua=";

    /** ...and the video's id (to ask for a fresh link to the same copy when YouTube stops taking the old one). */
    static final String ID_TAG = "&shadered-yt=";

    static String tag(String url, String userAgent, String id) {
        return url + UA_TAG + java.net.URLEncoder.encode(userAgent, java.nio.charset.StandardCharsets.UTF_8) + ID_TAG + id;
    }

    private static final Pattern ITAG = Pattern.compile("[?&]itag=(\\d+)");

    /**
     * A fresh link to the same copy (the same app, the same itag) of a video - YouTube refuses an old link part way
     * through now and then; null if it gave none.
     */
    /** A fresh link to the same copy, from the same app if it'll give one, else from any of them: its link and user agent. */
    /** When a video's fresh links were last asked for in vain (not asked again for 30 s - nor while YouTube's refusing). */
    private static final java.util.Map<String, Long> NO_FRESH = new java.util.concurrent.ConcurrentHashMap<>();

    @Nullable
    static String[] freshAny(String id, String oldUrl, String userAgent) {
        long now = System.currentTimeMillis();
        if (refusing() || now - NO_FRESH.getOrDefault(id, 0L) < 30_000L) {
            return null;
        }
        String[] got = freshAny0(id, oldUrl, userAgent);
        if (got == null) {
            if (NO_FRESH.size() > 64) NO_FRESH.clear();
            NO_FRESH.put(id, now);
        }
        return got;
    }

    @Nullable
    private static String[] freshAny0(String id, String oldUrl, String userAgent) {
        String same = fresh(id, oldUrl, userAgent);
        if (same != null) {
            return new String[] {same, userAgent};
        }
        for (Client c : CLIENTS) {
            if (!c.userAgent.equals(userAgent)) {
                String u = fresh(id, oldUrl, c.userAgent);
                if (u != null) {
                    return new String[] {u, c.userAgent};
                }
            }
        }
        return null;
    }

    @Nullable
    static String fresh(String id, String oldUrl, String userAgent) {
        Matcher m = ITAG.matcher(oldUrl);
        if (!m.find()) {
            return null;
        }
        String itag = m.group(1);
        for (Client c : CLIENTS) {
            if (!c.userAgent.equals(userAgent)) {
                continue;
            }
            try {
                JsonObject root = player(c, id);
                JsonObject streaming = root == null ? null : obj(root, "streamingData");
                if (streaming == null) {
                    return null;
                }
                for (String list : new String[] {"adaptiveFormats", "formats"}) {
                    JsonArray all = streaming.has(list) ? streaming.getAsJsonArray(list) : null;
                    if (all == null) continue;
                    for (JsonElement el : all) {
                        JsonObject f = el.getAsJsonObject();
                        if (f.has("itag") && itag.equals(f.get("itag").getAsString()) && str(f, "url") != null) {
                            return str(f, "url");
                        }
                    }
                }
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    /** A link to an HLS list to be read by Java (HlsSource). */
    static final String HLS = "shadered-hls:";
    private static final Pattern BANDWIDTH = Pattern.compile("BANDWIDTH=(\\d+)");
    private static final Pattern RES = Pattern.compile("RESOLUTION=(\\d+)x(\\d+)");
    private static final Pattern URI_ATTR = Pattern.compile("URI=\"([^\"]+)\"");

    /**
     * From an HLS master list: its picture's list (the best up to 1080p, H.264 first) and its sound's (the AAC one, else
     * the picture's own, which carries its sound too); null if it can't be read.
     */
    @Nullable
    private static String[] hlsStreams(String master, String userAgent) {
        return hlsStreams(master, userAgent, false);
    }

    /**
     * As above; plain: the lists themselves (for a live stream - FFmpeg reads a live list again as it grows, a picture
     * and a sound list each, rather than every quality YouTube has at once).
     */
    @Nullable
    private static String[] hlsStreams(String master, String userAgent, boolean plain) {
        try {
            HttpResponse<String> res = HTTP.send(HttpRequest.newBuilder(URI.create(master)).timeout(Duration.ofSeconds(10))
                    .header("User-Agent", userAgent).GET().build(), HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                return null;
            }
            String[] lines = res.body().split("\n");
            URI base = URI.create(master);
            String audio = null, video = null, lowest = null;
            long best = -1, lowestBw = Long.MAX_VALUE;
            for (int i = 0; i < lines.length; i++) {
                String l = lines[i].trim();
                if (l.startsWith("#EXT-X-MEDIA:") && l.contains("TYPE=AUDIO")) {
                    Matcher u = URI_ATTR.matcher(l);
                    if (u.find() && (audio == null || l.contains("GROUP-ID=\"234\""))) {
                        audio = u.group(1);
                    }
                } else if (l.startsWith("#EXT-X-STREAM-INF:") && i + 1 < lines.length) {
                    Matcher r = RES.matcher(l);
                    int h = r.find() ? Integer.parseInt(r.group(2)) : 0;
                    if (h > 1080) {
                        continue;
                    }
                    long score = h * 10L + (l.contains("avc1") ? 5 : 0);
                    String uri = lines[i + 1].trim();
                    Matcher bw = BANDWIDTH.matcher(l);
                    long b = bw.find() ? Long.parseLong(bw.group(1)) : Long.MAX_VALUE - 1;
                    if (b < lowestBw && !uri.startsWith("#") && !l.contains("AUDIO=")) {
                        lowestBw = b; // (the smallest with its sound in it: the sound's, without a sound list of its own)
                        lowest = uri;
                    }
                    if (score > best && !uri.startsWith("#")) {
                        best = score;
                        video = uri;
                    }
                }
            }
            if (audio == null) {
                audio = lowest != null ? lowest : video;
            }
            if (video == null && audio == null) {
                return null;
            }
            String ua = UA_TAG + java.net.URLEncoder.encode(userAgent, java.nio.charset.StandardCharsets.UTF_8);
            String v = video != null ? video : audio, a = audio;
            if (plain) {
                return new String[] {base.resolve(v).toString(), base.resolve(a).toString()};
            }
            return new String[] {HLS + base.resolve(v) + ua, HLS + base.resolve(a) + ua};
        } catch (Exception e) {
            return null;
        }
    }

    /** YouTube's player asked about a video as this app, as this visitor (ytm-rs: the visionOS player needs one). */
    private static HttpRequest playerRequest(Client c, String id, String visitor) {
        String vd = visitor.isEmpty() ? "" : ",\"visitorData\":\"" + visitor + "\"";
        String body = "{\"context\":{\"client\":{\"clientName\":\"" + c.name + "\",\"clientVersion\":\"" + c.version + "\"," + c.extra
                + ",\"hl\":\"en\",\"gl\":\"US\"" + vd + "}},\"videoId\":\"" + id + "\",\"contentCheckOk\":true,\"racyCheckOk\":true}";
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("https://www.youtube.com/youtubei/v1/player?prettyPrint=false"))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("User-Agent", c.userAgent)
                .header("X-YouTube-Client-Name", Integer.toString(c.id))
                .header("X-YouTube-Client-Version", c.version)
                .header("Origin", "https://www.youtube.com");
        if (!visitor.isEmpty()) {
            b.header("X-Goog-Visitor-Id", visitor);
        }
        return b.POST(HttpRequest.BodyPublishers.ofString(body)).build();
    }

    private static volatile String visitor = "";
    private static volatile long visitorAt;
    private static final Pattern VISITOR = Pattern.compile("\"VISITOR_DATA\":\"([^\"]+)\"");

    /**
     * An anonymous visitor id, from music.youtube.com's own page (as ytm-rs gets it; kept an hour, or fresh when
     * asked); "" if none came.
     */
    private static volatile long visitorTriedAt;

    static String visitorData(boolean fresh) {
        long now = System.currentTimeMillis();
        if (!fresh && !visitor.isEmpty() && now - visitorAt < 3_600_000L) {
            return visitor;
        }
        if (now - visitorTriedAt < 120_000L && (visitor.isEmpty() || !fresh)) {
            return visitor; // (asked a moment ago and none came: not asked again, every video, till a while has passed)
        }
        visitorTriedAt = now;
        try {
            HttpResponse<String> res = HTTP.send(HttpRequest.newBuilder(URI.create("https://music.youtube.com")).timeout(Duration.ofSeconds(15))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36")
                    .header("Cookie", "SOCS=CAISAiAD").GET().build(), HttpResponse.BodyHandlers.ofString());
            String vd = null;
            for (String c : res.headers().allValues("set-cookie")) {
                if (c.startsWith("__Secure-YEC=")) {
                    String v = c.substring(13).split(";")[0];
                    if (!v.isEmpty()) vd = v;
                }
            }
            if (vd == null) {
                Matcher m = VISITOR.matcher(res.body());
                if (m.find()) vd = m.group(1);
            }
            if (vd != null) {
                visitor = vd.replace("\\u003d", "=").replace("%3D", "=");
                visitorAt = System.currentTimeMillis();
            }
            com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ television: YouTube visitor id {}", vd == null ? "not found" : "got");
        } catch (Exception e) {
            com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ television: no YouTube visitor id ({})", e.toString());
        }
        return visitor;
    }

    /** One thing a search found: its video, name, who made it, how long, its picture. */
    public record Found(String id, String title, String by, String length, String thumb) {}

    /** What YouTube (videos) or YouTube Music (songs) finds for these words: up to 20. */
    public static java.util.List<Found> search(String words, boolean songs) throws Exception {
        String visitor = visitorData(false);
        String host = songs ? "https://music.youtube.com" : "https://www.youtube.com";
        String ctx = "{\"client\":{\"clientName\":\"" + (songs ? "WEB_REMIX" : "WEB") + "\",\"clientVersion\":\""
                + (songs ? "1.20250310.01.00" : "2.20250312.04.00") + "\",\"hl\":\"en\",\"gl\":\"US\""
                + (visitor.isEmpty() ? "" : ",\"visitorData\":\"" + visitor + "\"") + "}}";
        String body = "{\"context\":" + ctx + ",\"query\":" + new com.google.gson.JsonPrimitive(words)
                + (songs ? ",\"params\":\"EgWKAQIIAWoMEA4QChADEAQQCRAF\"" : ",\"params\":\"EgIQAQ%3D%3D\"") + "}";
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(host + "/youtubei/v1/search?prettyPrint=false"))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36")
                .header("Origin", host).header("Referer", host + "/").header("Cookie", "SOCS=CAISAiAD");
        if (!visitor.isEmpty()) rb.header("X-Goog-Visitor-Id", visitor);
        HttpResponse<String> res = HTTP.send(rb.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new Exception("YouTube's search didn't answer (" + res.statusCode() + ")");
        }
        java.util.List<Found> out = new java.util.ArrayList<>();
        found(JsonParser.parseString(res.body()), songs, out);
        return out;
    }

    private static void found(com.google.gson.JsonElement el, boolean songs, java.util.List<Found> out) {
        if (out.size() >= 20) return;
        if (el.isJsonArray()) {
            for (com.google.gson.JsonElement e : el.getAsJsonArray()) found(e, songs, out);
            return;
        }
        if (!el.isJsonObject()) return;
        JsonObject o = el.getAsJsonObject();
        String kind = songs ? "musicResponsiveListItemRenderer" : "videoRenderer";
        if (o.has(kind) && o.get(kind).isJsonObject()) {
            try {
                JsonObject r = o.getAsJsonObject(kind);
                if (songs) {
                    if (!r.has("playlistItemData")) return;
                    String id = r.getAsJsonObject("playlistItemData").get("videoId").getAsString();
                    var cols = r.getAsJsonArray("flexColumns");
                    String title = runs(cols.get(0).getAsJsonObject().getAsJsonObject("musicResponsiveListItemFlexColumnRenderer").getAsJsonObject("text"));
                    String second = cols.size() > 1 ? runs(cols.get(1).getAsJsonObject().getAsJsonObject("musicResponsiveListItemFlexColumnRenderer").getAsJsonObject("text")) : "";
                    String length = "";
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+:\\d{2}(?::\\d{2})?)\\s*$").matcher(second);
                    if (m.find()) {
                        length = m.group(1);
                        second = second.substring(0, m.start()).replaceAll("[\\s\u2022]+$", "");
                    }
                    String thumb = "";
                    try {
                        var t = r.getAsJsonObject("thumbnail").getAsJsonObject("musicThumbnailRenderer").getAsJsonObject("thumbnail").getAsJsonArray("thumbnails");
                        thumb = t.get(0).getAsJsonObject().get("url").getAsString();
                    } catch (RuntimeException ignored) {
                        // (none)
                    }
                    out.add(new Found(id, title, second.replaceFirst("^Song\\s*\u2022\\s*", ""), length, thumb));
                } else {
                    String id = r.get("videoId").getAsString();
                    String title = runs(r.getAsJsonObject("title"));
                    String by = r.has("ownerText") ? runs(r.getAsJsonObject("ownerText")) : "";
                    String length = r.has("lengthText") && r.getAsJsonObject("lengthText").has("simpleText")
                            ? r.getAsJsonObject("lengthText").get("simpleText").getAsString() : "live";
                    var t = r.getAsJsonObject("thumbnail").getAsJsonArray("thumbnails");
                    String thumb = t.get(0).getAsJsonObject().get("url").getAsString();
                    out.add(new Found(id, title, by, length, thumb));
                }
            } catch (RuntimeException ignored) {
                // (not one we can read)
            }
            return;
        }
        for (var e : o.entrySet()) found(e.getValue(), songs, out);
    }

    /** A text's words (its runs, joined; or its simple text). */
    private static String runs(JsonObject text) {
        if (text == null) return "";
        if (text.has("simpleText")) return text.get("simpleText").getAsString();
        StringBuilder b = new StringBuilder();
        if (text.has("runs")) for (var r : text.getAsJsonArray("runs")) b.append(r.getAsJsonObject().get("text").getAsString());
        return b.toString();
    }

    /** The first song YouTube Music finds for these words (its video id), or - none - the first video YouTube does. */
    private static final java.util.Map<String, String> SONGS = new java.util.concurrent.ConcurrentHashMap<>();

    @Nullable
    static String searchSong(String words) {
        String had = SONGS.get(words);
        if (had != null) {
            return had; // (found before: a Spotify list played again, or round)
        }
        String id = searchSong0(words);
        if (id != null) {
            if (SONGS.size() > 512) SONGS.clear();
            SONGS.put(words, id);
        }
        return id;
    }

    @Nullable
    private static String searchSong0(String words) {
        String visitor = visitorData(false);
        com.google.gson.JsonPrimitive query = new com.google.gson.JsonPrimitive(words);
        for (int attempt = 0; attempt < 3; attempt++) {
            boolean remix = attempt < 2;
            String host = remix ? "https://music.youtube.com" : "https://www.youtube.com";
            String ctx = "{\"client\":{\"clientName\":\"" + (remix ? "WEB_REMIX" : "WEB") + "\",\"clientVersion\":\""
                    + (remix ? "1.20250310.01.00" : "2.20250312.04.00") + "\",\"hl\":\"en\",\"gl\":\"US\""
                    + (visitor.isEmpty() ? "" : ",\"visitorData\":\"" + visitor + "\"") + "}}";
            // (songs only, first; then anything YouTube Music has; then YouTube)
            String body = "{\"context\":" + ctx + ",\"query\":" + query + (attempt == 0 ? ",\"params\":\"EgWKAQIIAWoMEA4QChADEAQQCRAF\"" : "") + "}";
            try {
                HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(host + "/youtubei/v1/search?prettyPrint=false"))
                        .timeout(Duration.ofSeconds(15))
                        .header("Content-Type", "application/json")
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36")
                        .header("Origin", host).header("Referer", host + "/").header("Cookie", "SOCS=CAISAiAD");
                if (!visitor.isEmpty()) rb.header("X-Goog-Visitor-Id", visitor);
                HttpResponse<String> res = HTTP.send(rb.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() != 200) continue;
                String id = firstVideo(JsonParser.parseString(res.body()), remix ? "musicResponsiveListItemRenderer" : "videoRenderer");
                if (id != null) {
                    com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ television: \"{}\" found as {}", words, id);
                    return id;
                }
            } catch (Exception e) {
                // (next way)
            }
        }
        return null;
    }

    /** The first video of this kind of result anywhere in a search's answer. */
    @Nullable
    private static String firstVideo(com.google.gson.JsonElement el, String kind) {
        if (el.isJsonArray()) {
            for (com.google.gson.JsonElement e : el.getAsJsonArray()) {
                String f = firstVideo(e, kind);
                if (f != null) return f;
            }
            return null;
        }
        if (!el.isJsonObject()) return null;
        JsonObject o = el.getAsJsonObject();
        if (o.has(kind) && o.get(kind).isJsonObject()) {
            JsonObject r = o.getAsJsonObject(kind);
            if (r.has("videoId")) return r.get("videoId").getAsString();
            if (r.has("playlistItemData") && r.getAsJsonObject("playlistItemData").has("videoId")) {
                return r.getAsJsonObject("playlistItemData").get("videoId").getAsString();
            }
            return null; // (an artist, an album: not a song)
        }
        for (var e : o.entrySet()) {
            String f = firstVideo(e.getValue(), kind);
            if (f != null) return f;
        }
        return null;
    }

    /** YouTube's player answer for a video, asked as this app; null if it didn't answer. */
    @Nullable
    private static JsonObject player(Client c, String id) throws Exception {
        HttpRequest req = playerRequest(c, id, visitorData(false));
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        return res.statusCode() == 200 ? JsonParser.parseString(res.body()).getAsJsonObject() : null;
    }

    /** Until when YouTube's refusing this computer outright (every app answered 403/429): asked again sooner, it only
     *  keeps refusing - and longer - so nothing's asked till then. */
    private static volatile long refusedUntil;

    /** Videos' links found lately (10 min - YouTube's last hours): the same song on a TV and a pocket player, or
     *  started again, isn't asked for again. Let go of when they don't play ({@link #forget}). */
    private record Found2(Streams streams, long at) {}
    private static final java.util.Map<String, Found2> RESOLVED = new java.util.concurrent.ConcurrentHashMap<>();

    /** Its links let go of (they didn't play: asked for afresh next time). */
    static void forget(@Nullable String id) {
        if (id != null) {
            RESOLVED.remove(id);
        }
    }

    /** Whether YouTube's refusing this computer right now (nothing's asked of it till it stops). */
    static boolean refusing() {
        return refusedUntil > System.currentTimeMillis();
    }

    static Streams resolve(String id) throws Exception {
        long now = System.currentTimeMillis();
        Found2 known = RESOLVED.get(id);
        if (known != null && now - known.at() < 600_000L) {
            com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ television: {}'s links found a moment ago - used again", id);
            return known.streams();
        }
        if (RESOLVED.size() > 64) {
            RESOLVED.values().removeIf(f -> now - f.at() >= 600_000L);
        }
        long wait = refusedUntil - now;
        if (wait > 0) {
            throw new Exception("YouTube is refusing this connection for now - try again in " + (wait / 1000 + 1) + " s");
        }
        String why = "YouTube didn't answer";
        int refused = 0;
        // (every app's copies that really read, the first app's first: YouTube refuses one app's now and then)
        java.util.List<String> allVideo = new java.util.ArrayList<>(), allAudio = new java.util.ArrayList<>();
        String fTitle = null, fAuthor = "", fThumb = "", fAgent = "";
        long fSeconds = 0;
        String visitor = visitorData(false);
        for (Client c : CLIENTS) {
            HttpRequest req = playerRequest(c, id, visitor);
            HttpResponse<String> res;
            try {
                res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            } catch (Exception e) {
                why = "couldn't reach YouTube";
                continue;
            }
            if (res.statusCode() != 200) {
                why = "YouTube answered " + res.statusCode();
                if (res.statusCode() == 403 || res.statusCode() == 429) {
                    refused++;
                }
                continue;
            }
            JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
            JsonObject status = obj(root, "playabilityStatus");
            String state = status == null ? "" : str(status, "status");
            if (!"OK".equals(state)) {
                String reason = status == null ? null : str(status, "reason");
                why = reason != null && !reason.isEmpty() ? reason : "YouTube won't play it here (" + state + ")";
                if (reason != null && reason.toLowerCase(java.util.Locale.ROOT).contains("not a bot")) {
                    refused++; // (YouTube's "sign in to confirm you're not a bot": this computer refused, not the video)
                }
                continue;
            }
            JsonObject details = obj(root, "videoDetails");
            String title = details == null ? "" : str(details, "title");
            boolean live = details != null && details.has("isLive") && details.get("isLive").getAsBoolean();
            String author = details == null || str(details, "author") == null ? "" : str(details, "author");
            long seconds = 0;
            try {
                seconds = details == null || str(details, "lengthSeconds") == null ? 0 : Long.parseLong(str(details, "lengthSeconds"));
            } catch (NumberFormatException ignored) {
            }
            String thumb = "";
            JsonObject th = details == null ? null : obj(details, "thumbnail");
            if (th != null && th.has("thumbnails")) {
                JsonArray all = th.getAsJsonArray("thumbnails");
                int bestW = -1;
                for (JsonElement t : all) {
                    JsonObject to = t.getAsJsonObject();
                    int tw = to.has("width") ? to.get("width").getAsInt() : 0;
                    if (tw > bestW && str(to, "url") != null) {
                        bestW = tw;
                        thumb = str(to, "url");
                    }
                }
            }
            JsonObject streaming = obj(root, "streamingData");
            if (streaming == null) {
                why = "YouTube gave no way to play it";
                continue;
            }
            String hls = str(streaming, "hlsManifestUrl");
            if (live && hls != null) {
                // (a live stream: one quality's list for its picture (up to 1080p), the smallest's for its sound - not the
                // master list, which had FFmpeg fetching every quality at once, twice over: the live streams' lag)
                String[] h = hlsStreams(hls, c.userAgent, true);
                if (h != null) {
                    com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ television: live stream - its picture's and sound's own lists");
                    return new Streams(java.util.List.of(h[0], hls), java.util.List.of(h[1], hls), title, true, c.userAgent, author, thumb, seconds);
                }
                return new Streams(java.util.List.of(hls), java.util.List.of(hls), title, true, c.userAgent, author, thumb, seconds);
            }
            java.util.List<String> video = ranked(streaming.getAsJsonArray("adaptiveFormats"), true);
            java.util.List<String> audio = ranked(streaming.getAsJsonArray("adaptiveFormats"), false);
            // (the copy with both, last: lower quality, but YouTube seldom refuses it)
            java.util.List<String> muxed = ranked(streaming.getAsJsonArray("formats"), true);
            video.addAll(muxed);
            audio.addAll(muxed);
            if (hls != null) {
                video.add(hls);
                audio.add(hls);
            }
            // (only the copies YouTube really lets this computer read: each tried with a small download first)
            video = working(video, c.userAgent, id);
            audio = working(audio, c.userAgent, id);
            if (c.name.equals("VISIONOS")) {
                com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ television: visionOS gave {}", hls == null ? "no HLS list" : "an HLS list");
            }
            if (hls != null && c.name.equals("VISIONOS")) {
                // (its HLS pieces first: on some networks YouTube cuts this app's whole-file links off after 1 MiB -
                // about a minute of a song - but not its HLS pieces, as ytm-rs found)
                String[] h = hlsStreams(hls, c.userAgent);
                if (h != null) {
                    video.add(0, h[0]);
                    audio.add(0, h[1]);
                } else {
                    com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ television: visionOS's HLS list couldn't be read");
                }
            }
            if (video.isEmpty() || audio.isEmpty()) {
                why = "YouTube refused every copy of it";
                continue;
            }
            com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ television: YouTube's {} copies read", c.name);
            allVideo.addAll(video);
            allAudio.addAll(audio);
            if (fTitle == null) {
                fTitle = title;
                fAuthor = author;
                fThumb = thumb;
                fSeconds = seconds;
                fAgent = c.userAgent;
            }
            if (allVideo.size() > 6) {
                break; // (plenty to try)
            }
        }
        if (fTitle == null) {
            if (refused == CLIENTS.length) {
                refusedUntil = System.currentTimeMillis() + 60_000;
                com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Shadered+ television: YouTube refused every app ({}) - not asking again for a minute", why);
                why = "YouTube is refusing this connection for now - try again in a minute";
            }
            throw new Exception(why);
        }
        Streams found = new Streams(allVideo, allAudio, fTitle, false, fAgent, fAuthor, fThumb, fSeconds);
        RESOLVED.put(id, new Found2(found, System.currentTimeMillis()));
        return found;
    }

    /**
     * Its pictures (H.264 first, then VP9; up to 1080p) or sounds (AAC first, the plain mix before a quietened or
     * dubbed one; higher bit rate first) that come with a plain link, best first.
     */
    private static java.util.List<String> ranked(@Nullable JsonArray formats, boolean video) {
        java.util.List<long[]> scores = new java.util.ArrayList<>();
        java.util.List<String> urls = new java.util.ArrayList<>();
        if (formats == null) {
            return urls;
        }
        for (JsonElement el : formats) {
            JsonObject f = el.getAsJsonObject();
            String url = str(f, "url"), mime = str(f, "mimeType");
            if (url == null || mime == null || mime.startsWith(video ? "audio/" : "video/")) {
                continue;
            }
            long score;
            if (video) {
                int h = f.has("height") ? f.get("height").getAsInt() : 0;
                if (h > 1080 || mime.contains("av01")) {
                    continue;
                }
                score = h * 10L + (mime.contains("avc1") ? 5 : mime.contains("vp9") || mime.contains("vp09") ? 3 : 0);
            } else {
                long rate = f.has("bitrate") ? f.get("bitrate").getAsLong() : 0;
                boolean drc = f.has("isDrc") && f.get("isDrc").getAsBoolean();
                JsonObject track = obj(f, "audioTrack");
                boolean original = track == null || !track.has("audioIsDefault") || track.get("audioIsDefault").getAsBoolean();
                score = (mime.contains("mp4a") ? 4_000_000_000L : 0) + (drc ? 0 : 2_000_000_000L) + (original ? 1_000_000_000L : 0) + rate;
            }
            scores.add(new long[] {score, urls.size()});
            urls.add(url);
        }
        scores.sort((x, y) -> Long.compare(y[0], x[0]));
        java.util.List<String> out = new java.util.ArrayList<>();
        for (long[] sc : scores) {
            out.add(urls.get((int) sc[1]));
        }
        return out;
    }

    /**
     * From the first copy that gives a small download whole (up to a few tried), the rest after it - each with the
     * user agent to read it with; empty if none did.
     */
    private static java.util.List<String> working(java.util.List<String> urls, String userAgent, String id) {
        for (int i = 0; i < urls.size() && i < 4; i++) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(urls.get(i))).timeout(Duration.ofSeconds(10))
                        .header("User-Agent", userAgent).header("Range", "bytes=0-262143").GET().build();
                HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
                if ((res.statusCode() == 200 || res.statusCode() == 206) && res.body().length > 1000) {
                    java.util.List<String> out = new java.util.ArrayList<>();
                    for (String u : urls.subList(i, urls.size())) {
                        out.add(u.contains("googlevideo.com") ? tag(u, userAgent, id) : u);
                    }
                    return out;
                }
                com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ television: a YouTube copy answered {}", res.statusCode());
            } catch (Exception ignored) {
                // (the next)
            }
        }
        return new java.util.ArrayList<>();
    }

    @Nullable
    private static JsonObject obj(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : null;
    }

    @Nullable
    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : null;
    }

    private YouTube() {}
}
