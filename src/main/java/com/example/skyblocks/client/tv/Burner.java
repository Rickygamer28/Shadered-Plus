package com.example.skyblocks.client.tv;

import com.example.skyblocks.ModComponents;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * What goes on a record burned at a Gaming PC: read from its link (a song, album or playlist - YouTube, YouTube Music
 * or Spotify) or from a search's find - its name, artist, cover and tracks. Its music isn't copied: the record keeps
 * the link and is streamed when played.
 */
public final class Burner {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();

    private Burner() {}

    public static boolean looksLikeLink(String s) {
        return s.matches("(?i)^(https?://|spotify:).+") || YouTube.id(s) != null || Spotify.is(s);
    }

    /** A search's find, as a record. */
    public static ModComponents.Burned of(YouTube.Found f, boolean song) {
        String src = (song ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=") + f.id();
        return new ModComponents.Burned(src, f.title(), f.by(), bigCover(f.thumb(), f.id()), List.of(f.title()), seconds(f.length()), "");
    }

    /** A link, as a record (asks YouTube or Spotify about it: off the game's thread). */
    public static ModComponents.Burned of(String link) throws Exception {
        link = link.trim();
        if (Playlist.is(link)) {
            Playlist.List2 l = Playlist.resolve(link);
            List<String> tracks = new ArrayList<>();
            for (Playlist.Entry e : l.entries()) tracks.add(e.title().isEmpty() ? "Track " + (tracks.size() + 1) : e.title());
            String name, artist = "", cover = "";
            if (Spotify.is(link)) {
                String[] info = Spotify.INFO.getOrDefault(link, new String[] {"", "", ""});
                name = info[0];
                artist = info[1];
                cover = info[2];
            } else {
                name = Playlist.title(link);
            }
            if (cover.isEmpty() && !l.entries().isEmpty()) {
                // (its first song's picture, for a cover)
                String first = l.entries().get(0).source();
                if (first.startsWith(Spotify.SEARCH)) {
                    try {
                        first = Spotify.find(first);
                    } catch (Exception ignored) {
                        // (no cover)
                    }
                }
                String id = YouTube.id(first);
                if (id != null) cover = "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
            }
            if (artist.isEmpty() && !l.entries().isEmpty()) {
                String t = l.entries().get(0).title();
                int dash = t.indexOf(" - ");
                if (dash > 0 && Spotify.is(link)) artist = t.substring(0, dash);
            }
            if (name == null || name.isEmpty()) name = tracks.isEmpty() ? "Playlist" : tracks.get(0) + (tracks.size() > 1 ? " and more" : "");
            return new ModComponents.Burned(link, name, artist, cover, tracks.size() > 30 ? tracks.subList(0, 30) : tracks, 0, "");
        }
        String id = YouTube.id(link);
        if (id == null) {
            throw new Exception("that isn't a YouTube, YouTube Music or Spotify link");
        }
        // (a single video or song: its name and channel from YouTube's oEmbed - no player asked)
        String title = "", by = "";
        try {
            HttpResponse<String> res = HTTP.send(HttpRequest.newBuilder(URI.create("https://www.youtube.com/oembed?format=json&url="
                    + URLEncoder.encode("https://www.youtube.com/watch?v=" + id, StandardCharsets.UTF_8))).timeout(Duration.ofSeconds(10)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
                title = o.has("title") ? o.get("title").getAsString() : "";
                by = o.has("author_name") ? o.get("author_name").getAsString().replaceFirst(" - Topic$", "") : "";
            }
        } catch (Exception ignored) {
            // (nameless)
        }
        if (title.isEmpty()) title = "YouTube " + id;
        return new ModComponents.Burned(link, title, by, "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg", List.of(title), 0, "");
    }

    /** A search picture made big enough for a cover (YouTube Music's come tiny). */
    private static String bigCover(String thumb, String id) {
        if (thumb.contains("googleusercontent.com") || thumb.contains("ggpht.com")) {
            return thumb.replaceAll("=w\\d+-h\\d+.*$", "=w544-h544-l90-rj");
        }
        return thumb.isEmpty() ? "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg" : thumb;
    }

    private static int seconds(String length) {
        try {
            int s = 0;
            for (String p : length.split(":")) s = s * 60 + Integer.parseInt(p.trim());
            return s;
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
