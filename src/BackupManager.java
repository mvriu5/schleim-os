package de.schleimos.tv;

import android.content.SharedPreferences;
import android.os.SystemClock;
import java.net.URI;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/** The local TV owns control() and status(). The paired phone only sees ciphertext. */
final class BackupManager {
    private static final long TIMEOUT_MS = 5 * 60_000L;
    private static final ScheduledThreadPoolExecutor WORKER = new ScheduledThreadPoolExecutor(1);
    static { WORKER.setRemoveOnCancelPolicy(true); }
    private final SharedPreferences prefs;
    private final Runnable onRestored;
    private String state = "idle", code = "", error = "";
    private byte[] file;
    private long generation, deadline;
    private ScheduledFuture<?> timer;

    BackupManager(SharedPreferences prefs, Runnable onRestored) {
        this.prefs = prefs;
        this.onRestored = onRestored;
    }

    private void reset() {
        generation++;
        if (timer != null) timer.cancel(false);
        timer = null;
        file = null;
        state = "idle";
        code = error = "";
        deadline = 0;
    }

    private long begin(String next) {
        reset();
        state = next;
        long id = generation;
        deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS;
        timer = WORKER.schedule(() -> {
            synchronized (this) { if (id == generation) reset(); }
        }, TIMEOUT_MS, TimeUnit.MILLISECONDS);
        return id;
    }

    private synchronized boolean current(long id) {
        if (deadline > 0 && SystemClock.elapsedRealtime() >= deadline) reset();
        return generation == id;
    }

    synchronized JSONObject status() {
        current(generation);
        try {
            return new JSONObject().put("state", state).put("code", code).put("error", error);
        } catch (Exception impossible) { throw new IllegalStateException(impossible); }
    }

    synchronized byte[] download() {
        return current(generation) && state.equals("ready") ? file.clone() : null;
    }

    synchronized boolean upload(byte[] bytes) {
        current(generation);
        if (!(state.equals("idle") || state.equals("error")) || bytes == null ||
                bytes.length <= 48 || bytes.length > Vault.MAX_FILE_BYTES) return false;
        begin("upload");
        file = bytes.clone();
        return true;
    }

    synchronized void control(String action) {
        current(generation);
        if ("cancel".equals(action)) {
            reset();
        } else if ("export".equals(action) && (state.equals("idle") || state.equals("error"))) {
            long id = begin("encrypting");
            WORKER.execute(() -> exportFile(id));
        } else if (state.equals("upload") && action != null && action.matches("import:[0-9]{24}")) {
            long id = generation;
            state = "importing";
            WORKER.execute(() -> restore(id, action.substring(7)));
        }
    }

    private synchronized void failed(long id, String message) {
        if (!current(id)) return;
        reset();
        state = "error";
        error = message;
    }

    private void exportFile(long id) {
        if (!current(id)) return;
        try {
            SecureRandom random = new SecureRandom();
            StringBuilder digits = new StringBuilder(24);
            for (int i = 0; i < 24; i++) digits.append(random.nextInt(10));
            String pass = digits.toString();
            synchronized (this) { if (!current(id)) return; code = pass; }
            JSONObject data = new JSONObject().put("version", 1)
                    .put("config", new JSONObject(prefs.getString("config", "{}")))
                    .put("library", new JSONObject(prefs.getString("library", "{}")));
            validate(data);
            byte[] encrypted = Vault.encrypt(data.toString(), pass);
            synchronized (this) {
                if (!current(id)) return;
                file = encrypted;
                state = "ready";
            }
        } catch (Exception | StackOverflowError e) {
            failed(id, "Sicherung fehlgeschlagen. Prüfe Größe und Inhalt der Mediathek.");
        }
    }

    private void restore(long id, String pass) {
        byte[] encrypted;
        synchronized (this) {
            if (!current(id)) return;
            encrypted = file;
            file = null;
        }
        try {
            JSONObject data = new JSONObject(Vault.decrypt(encrypted, pass));
            validate(data);
            String config = data.getJSONObject("config").toString();
            String library = data.getJSONObject("library").toString();
            synchronized (this) {
                if (!current(id)) return;
                // One atomic in-memory update, with disk I/O queued by Android.
                prefs.edit().putString("config", config).putString("library", library).apply();
                reset();
            }
        } catch (Exception | StackOverflowError e) {
            failed(id, "Code oder Sicherungsdatei ungültig. Lade die Datei erneut hoch.");
            return;
        }
        onRestored.run();
    }

    private static final String APP = "[A-Za-z][A-Za-z0-9_.]{0,254}";
    private static final String ID = "t[ms][0-9]{1,16}";
    private static final String PROVIDER = "nfx|prv|dnp|wow|atv|pmp|hbo|rtl|joy|ard|zdf|crn|mgn|mubi|ytp";
    private static final Set<String> SERVICES = new HashSet<>(Arrays.asList(
            "netflix.com", "amazon.de", "amazon.com", "primevideo.com", "disneyplus.com",
            "ardmediathek.de", "zdf.de", "wowtv.de", "hbomax.com", "max.com", "paramountplus.com",
            "youtube.com", "tv.apple.com", "joyn.de", "plex.tv", "pluto.tv", "rtl.de",
            "crunchyroll.com", "mubi.com", "magentatv.de"));

    private static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid backup schema");
    }

    private static void keys(JSONObject obj, String... allowed) {
        Iterator<String> it = obj.keys();
        while (it.hasNext()) require(Arrays.asList(allowed).contains(it.next()));
    }

    private static String text(Object value, int max) {
        require(value instanceof String);
        String s = (String) value;
        require(s.length() <= max && !s.contains("<") && !s.contains(">") && s.indexOf(0) < 0);
        return s;
    }

    private static int integer(Object obj, int min, int max) {
        require(obj instanceof Number);
        int value = ((Number) obj).intValue();
        require(value >= min && value <= max && value == ((Number) obj).doubleValue());
        return value;
    }

    private static void strings(JSONObject o, String key, int limit, String pattern) throws Exception {
        if (!o.has(key)) return;
        JSONArray a = o.getJSONArray(key);
        require(a.length() <= limit);
        for (int i = 0; i < a.length(); i++) require(text(a.get(i), 255).matches(pattern));
    }

    private static void validate(JSONObject root) throws Exception {
        keys(root, "version", "config", "library");
        integer(root.get("version"), 1, 1);
        JSONObject config = root.getJSONObject("config"), lib = root.getJSONObject("library");
        keys(config, "hidden","order","sound","motion","clicks","delay","scene","mascot","lite","cinema","boot","contrast","profile","motionStyle","preload");
        if(config.has("motionStyle"))
            require(text(config.get("motionStyle"), 8).matches("adaptive|smooth|fast|off"));
        if(config.has("preload"))
            require(text(config.get("preload"), 8).matches("auto|saver|extended"));
        if(config.has("profile"))
            require(text(config.get("profile"), 11).matches("balanced|ultra|performance|eco"));
        strings(config, "hidden", 512, APP);
        strings(config, "order", 512, APP);
        for (String key : new String[]{"sound","motion","clicks","mascot","lite","boot","contrast"})
            if (config.has(key)) require(config.get(key) instanceof Boolean);
        if (config.has("cinema"))
            require(text(config.get("cinema"), 8).matches("off|scenes|trailer|still"));
        if (config.has("scene")) integer(config.get("scene"), 0, 4);
        if (config.has("delay"))
            require(Arrays.asList(0,2,5,10,15).contains(integer(config.get("delay"), 0, 15)));
        keys(lib, "watch", "scores", "services", "seen");
        strings(lib, "services", 15, PROVIDER);
        strings(lib, "seen", 20_000, ID);
        if (lib.has("scores")) {
            JSONObject scores = lib.getJSONObject("scores");
            require(scores.length() <= 10_000);
            Iterator<String> ids = scores.keys();
            while (ids.hasNext()) {
                String key = ids.next();
                require(key.matches(ID));
                JSONObject entry = scores.getJSONObject(key);
                keys(entry, "type", "genres", "year", "value");
                integer(entry.get("value"), 1, 5);
                metadata(entry);
            }
        }
        if (lib.has("watch")) {
            JSONArray watch = lib.getJSONArray("watch");
            require(watch.length() <= 1_000);
            for (int i = 0; i < watch.length(); i++) title(watch.getJSONObject(i));
        }
    }

    private static void metadata(JSONObject o) throws Exception {
        require(text(o.get("type"), 5).matches("Film|Serie"));
        integer(o.get("year"), 0, 2500);
        strings(o, "genres", 40, ".{1,100}");
    }

    private static void title(JSONObject o) throws Exception {
        keys(o, "id","title","imdbId","synopsis","rating","duration","genres","backdrop","backdrops",
                "trailer","year","poster","type","offers");
        require(text(o.get("id"), 24).matches(ID));
        require(!text(o.get("title"), 512).trim().isEmpty());
        metadata(o);
        if (o.has("synopsis")) text(o.get("synopsis"), 16_384);
        if (o.has("duration")) integer(o.get("duration"), 0, 100_000);
        if (o.has("rating")) {
            Object value = o.get("rating");
            require(value instanceof Number && ((Number) value).doubleValue() >= 0 &&
                    ((Number) value).doubleValue() <= 10);
        }
        if (o.has("imdbId")) require(text(o.get("imdbId"), 12).matches("(tt[0-9]{7,10})?"));
        if (o.has("trailer")) require(text(o.get("trailer"), 11).matches("([A-Za-z0-9_-]{11})?"));
        for (String key : new String[]{"poster","backdrop"}) {
            if (!o.has(key)) continue;
            String image = text(o.get(key), 2048);
            if (!trustedImage(image, key)) o.put(key, "");
        }
        if (o.has("backdrops")) {
            JSONArray images = o.getJSONArray("backdrops"), clean = new JSONArray();
            require(images.length() <= 3);
            for (int i = 0; i < images.length(); i++) {
                String image = text(images.get(i), 2048);
                if (trustedImage(image, "backdrop")) clean.put(image);
            }
            o.put("backdrops", clean);
        }
        if (!o.has("offers")) return;
        JSONArray offers = o.getJSONArray("offers");
        require(offers.length() <= 256);
        for (int i = 0; i < offers.length(); i++) {
            JSONObject offer = offers.getJSONObject(i);
            keys(offer, "name","kind","provider","appId","installed","url");
            require(!text(offer.get("name"), 160).isEmpty());
            require(text(offer.get("kind"), 10).matches("Abo|Gratis|Leihen|Kaufen"));
            if (offer.has("provider")) require(text(offer.get("provider"), 8).matches("("+PROVIDER+")?"));
            if (offer.has("appId")) require(text(offer.get("appId"), 255).matches("("+APP+")?"));
            // Installation state belongs to this device and is determined again by the launcher.
            offer.put("installed", false);
            if (offer.has("url") && !trustedLink(text(offer.get("url"), 8192))) offer.put("url", "");
        }
    }

    private static boolean trustedImage(String url, String key) {
        return url.startsWith("https://images.justwatch.com/" + key + "/") &&
                !url.contains("..") && !url.contains("\\") && !url.contains("%");
    }

    private static boolean trustedLink(String url) {
        try {
            URI u = URI.create(url);
            if (!"https".equals(u.getScheme()) || u.getUserInfo() != null || u.getPort() != -1 ||
                    u.getHost() == null) return false;
            for (String host : SERVICES)
                if (host.equals(u.getHost()) || u.getHost().endsWith("." + host)) return true;
        } catch (IllegalArgumentException ignored) {}
        return false;
    }
}
