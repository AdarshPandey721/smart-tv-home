package com.adarsh.tvvoice;

import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.provider.Settings;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Strict, on-device intent router for English / Hindi (Devanagari) / Hinglish TV voice commands.
 * Never guesses a random app when confidence is below {@link #MIN_FUZZY_SCORE}.
 */
final class VoiceRouter {
    private static final double MIN_FUZZY_SCORE = 0.72;
    private static final String PKG_SMARTTUBE = "org.smarttube.stable";
    private static final String PKG_YOUTUBE = "com.google.android.youtube.tv";

    private static final Set<String> FILLER_VERBS = new HashSet<>(Arrays.asList(
            "open", "launch", "start", "run", "kholo", "khol", "khul", "khole",
            "chala", "chalao", "karo", "kar", "do", "please", "pls", "app", "the", "a", "an",
            "mera", "mere", "pe", "par", "me", "mein", "on",
            "खोलो", "खोल", "ओपन", "करो", "कर", "दो", "पे", "पर", "में", "प्लीज", "ऐप"
    ));

    private static final List<String> TRAILING_POLITE = Arrays.asList(
            "please", "pls", "karo", "kar", "do", "करो", "कर", "दो", "प्लीज", "जी"
    );

    private static final List<String> PLAY_VERBS = Arrays.asList(
            "play", "chalao", "chala", "bajao", "sunao", "lagao", "dikhao", "search",
            "चलाओ", "चला", "बजाओ", "सुनाओ", "लगाओ", "दिखाओ", "प्ले", "सर्च"
    );

    private static final Map<String, String> APP_ALIASES = new HashMap<>();
    static {
        APP_ALIASES.put("movie box", "moviebox");
        APP_ALIASES.put("मूवी बॉक्स", "moviebox");
        APP_ALIASES.put("smart tube", "smarttube");
        APP_ALIASES.put("स्मार्ट ट्यूब", "smarttube");
        APP_ALIASES.put("स्मार्टट्यूब", "smarttube");
        APP_ALIASES.put("you tube", "youtube");
        APP_ALIASES.put("यूट्यूब", "youtube");
        APP_ALIASES.put("नेटफ्लिक्स", "netflix");
        APP_ALIASES.put("file explorer", "cx file explorer");
        APP_ALIASES.put("cx", "cx file explorer");
        APP_ALIASES.put("cx explorer", "cx file explorer");
        APP_ALIASES.put("files", "cx file explorer");
        APP_ALIASES.put("safety guard", "safety guard");
        APP_ALIASES.put("ram cleaner", "safety guard");
        APP_ALIASES.put("cleaner", "safety guard");
        APP_ALIASES.put("guard", "safety guard");
        APP_ALIASES.put("usb", "media player");
        APP_ALIASES.put("pendrive", "media player");
        APP_ALIASES.put("pen drive", "media player");
        APP_ALIASES.put("media", "media player");
        APP_ALIASES.put("local send", "localsend");
        APP_ALIASES.put("playz", "playz tv");
    }

    static final class RouteResult {
        final boolean matched;
        final boolean asyncWeather;
        final String message;

        RouteResult(boolean matched, String message) {
            this(matched, false, message);
        }

        RouteResult(boolean matched, boolean asyncWeather, String message) {
            this.matched = matched;
            this.asyncWeather = asyncWeather;
            this.message = message;
        }
    }

    private static final class AppEntry {
        final String packageName;
        final String label;
        final String normalized;

        AppEntry(String packageName, String label, String normalized) {
            this.packageName = packageName;
            this.label = label;
            this.normalized = normalized;
        }
    }

    private VoiceRouter() {}

    static RouteResult route(Context ctx, String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return new RouteResult(false, ctx.getString(R.string.status_unknown));
        }

        String original = rawText.trim();
        String norm = normalize(original);
        if (norm.isEmpty()) {
            return new RouteResult(false, ctx.getString(R.string.status_unknown));
        }

        // 1. System shortcuts (English + Hinglish + Hindi Devanagari)
        if (containsAny(norm,
                "volume up", "awaz badhao", "awaaz badhao", "volume badhao", "sound up", "louder", "awaz tez",
                "आवाज बढ़ाओ", "आवाज़ बढ़ाओ", "आवाज तेज", "तेज करो", "वॉल्यूम बढ़ाओ")) {
            adjustVolume(ctx, AudioManager.ADJUST_RAISE);
            return new RouteResult(true, "Volume up");
        }
        if (containsAny(norm,
                "volume down", "awaz kam", "awaaz kam", "volume kam", "sound down", "quieter", "awaz dheere",
                "आवाज कम", "आवाज़ कम", "धीरे करो", "वॉल्यूम कम")) {
            adjustVolume(ctx, AudioManager.ADJUST_LOWER);
            return new RouteResult(true, "Volume down");
        }
        if (containsAny(norm,
                "unmute", "awaz chalu", "awaaz chalu",
                "आवाज चालू", "आवाज़ चालू", "अनम्यूट")) {
            adjustVolume(ctx, AudioManager.ADJUST_UNMUTE);
            return new RouteResult(true, "Unmuted");
        }
        if (containsAny(norm,
                "mute", "chup", "silent", "awaz band", "awaaz band",
                "म्यूट", "चुप", "आवाज बंद", "आवाज़ बंद")) {
            adjustVolume(ctx, AudioManager.ADJUST_TOGGLE_MUTE);
            return new RouteResult(true, "Mute toggled");
        }
        if (isExactOrVerbPhrase(norm, "home", "ghar", "home screen", "होम", "घर")) {
            Intent home = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(home);
            return new RouteResult(true, "Going Home");
        }
        if (containsAny(norm, "bluetooth", "pair device", "pair remote", "remote pair", "accessories", "ब्लूटूथ")) {
            if (openBluetooth(ctx)) {
                return new RouteResult(true, "Opening Bluetooth…");
            }
            return new RouteResult(false, "Bluetooth settings unavailable");
        }
        if (isExactOrVerbPhrase(norm, "settings", "setting", "tv settings", "system settings", "सेटिंग", "सेटिंग्स")) {
            Intent settings = new Intent(Settings.ACTION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(settings);
            return new RouteResult(true, "Opening Settings…");
        }
        if (containsAny(norm,
                "weather", "mausam", "temperature", "barish", "garmi", "thandi",
                "मौसम", "तापमान", "बारिश", "गर्मी", "ठंड", "ठंडी")) {
            return new RouteResult(true, true, "Checking weather…");
        }
        if (containsAny(norm,
                "live tv", "tcl channel", "channels", "tv chalao",
                "लाइव टीवी", "टीवी चलाओ")
                || isExactOrVerbPhrase(norm, "channel", "live channels", "चैनल")) {
            return openLiveChannels(ctx);
        }

        // 2. Explicit YouTube search / play
        if (norm.contains("youtube") || norm.contains("you tube") || norm.contains("यूट्यूब")) {
            String query = stripKeywords(norm,
                    "youtube", "you tube", "यूट्यूब",
                    "play", "search", "on", "par", "pe", "me", "mein",
                    "chalao", "chala", "bajao", "sunao", "lagao", "dikhao", "open", "kholo",
                    "प्ले", "सर्च", "पर", "पे", "में", "चलाओ", "चला", "बजाओ", "सुनाओ", "लगाओ", "दिखाओ", "खोलो", "करो", "दो");
            if (!query.isEmpty()) {
                boolean ok = searchVideo(ctx, PKG_YOUTUBE, query);
                return new RouteResult(ok, ok ? "YouTube: " + query : "YouTube not installed");
            }
            AppEntry yt = findBestApp(ctx, "youtube", MIN_FUZZY_SCORE);
            if (yt != null) return openApp(ctx, yt);
        }

        // 3. Explicit SmartTube search / play
        if (norm.contains("smarttube") || norm.contains("smart tube") || norm.contains("स्मार्ट ट्यूब") || norm.contains("स्मार्टट्यूब")) {
            String query = stripKeywords(norm,
                    "smarttube", "smart tube", "स्मार्ट", "ट्यूब", "स्मार्टट्यूब",
                    "play", "search", "on", "par", "pe", "me", "mein",
                    "chalao", "chala", "bajao", "sunao", "lagao", "dikhao", "open", "kholo",
                    "प्ले", "सर्च", "पर", "पे", "में", "चलाओ", "चला", "बजाओ", "सुनाओ", "लगाओ", "दिखाओ", "खोलो", "करो", "दो");
            if (!query.isEmpty()) {
                boolean ok = searchVideo(ctx, PKG_SMARTTUBE, query);
                return new RouteResult(ok, ok ? "SmartTube: " + query : "SmartTube not installed");
            }
            AppEntry st = findBestApp(ctx, "smarttube", MIN_FUZZY_SCORE);
            if (st != null) return openApp(ctx, st);
        }

        // 4. Generic play/chalao/चलाओ phrase → SmartTube default (UTF-8 encoded, supports Devanagari)
        String playQuery = extractPlayQuery(norm);
        if (playQuery != null && !playQuery.isEmpty()) {
            String mapped = APP_ALIASES.getOrDefault(playQuery, playQuery);
            AppEntry directApp = findBestApp(ctx, mapped, 0.88);
            if (directApp != null && (endsWithAny(norm, "chalao", "chala", "kholo", "चलाओ", "चला", "खोलो"))) {
                return openApp(ctx, directApp);
            }
            boolean ok = searchVideo(ctx, PKG_SMARTTUBE, playQuery);
            if (!ok) ok = searchVideo(ctx, PKG_YOUTUBE, playQuery);
            return new RouteResult(ok, ok ? "Playing: " + playQuery : "No video player found");
        }

        // 5. Dynamic installed app launch (ANY installed TV/standard app)
        String appTarget = stripFillerVerbs(norm);
        if (APP_ALIASES.containsKey(appTarget)) {
            appTarget = APP_ALIASES.get(appTarget);
        }
        if (appTarget.isEmpty()) {
            return new RouteResult(false, ctx.getString(R.string.status_unknown));
        }

        AppEntry match = findBestApp(ctx, appTarget, MIN_FUZZY_SCORE);
        if (match != null) {
            return openApp(ctx, match);
        }

        return new RouteResult(false, ctx.getString(R.string.status_unknown));
    }

    private static RouteResult openApp(Context ctx, AppEntry entry) {
        PackageManager pm = ctx.getPackageManager();
        Intent launch = pm.getLeanbackLaunchIntentForPackage(entry.packageName);
        if (launch == null) {
            launch = pm.getLaunchIntentForPackage(entry.packageName);
        }
        if (launch == null) {
            return new RouteResult(false, "Cannot open " + entry.label);
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(launch);
            return new RouteResult(true, "Opening " + entry.label + "…");
        } catch (ActivityNotFoundException | SecurityException e) {
            return new RouteResult(false, "Cannot open " + entry.label);
        }
    }

    private static boolean searchVideo(Context ctx, String pkg, String query) {
        if (!isInstalled(ctx, pkg)) return false;
        try {
            String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name());
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + encoded))
                    .setPackage(pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(view);
            return true;
        } catch (Exception ignored) {
            try {
                Intent search = new Intent(Intent.ACTION_SEARCH)
                        .setPackage(pkg)
                        .putExtra(SearchManager.QUERY, query)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(search);
                return true;
            } catch (Exception ignored2) {
                return false;
            }
        }
    }

    private static RouteResult openLiveChannels(Context ctx) {
        Intent channelIntent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(
                        Uri.parse("content://android.media.tv/channel?input=com.tcl.channelplus%2Fcom.tcl.iptv.service.InputService"),
                        "vnd.android.cursor.dir/channel"
                )
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(channelIntent);
            return new RouteResult(true, "Opening Live Channels…");
        } catch (ActivityNotFoundException | SecurityException ignored) {
            Intent fallback = new Intent()
                    .setComponent(new ComponentName("com.tcl.tv", "com.tcl.tv.TVActivity"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                ctx.startActivity(fallback);
                return new RouteResult(true, "Opening Live TV…");
            } catch (ActivityNotFoundException | SecurityException ex) {
                return new RouteResult(false, "Live TV not available");
            }
        }
    }

    private static boolean openBluetooth(Context ctx) {
        ComponentName[] targets = new ComponentName[]{
                new ComponentName("com.android.tv.settings", "com.tcl.android.tv.settings.accessories.AccessoriesActivity"),
                new ComponentName("com.android.tv.settings", "com.android.tv.settings.accessories.AddAccessoryActivity"),
                new ComponentName("com.tcl.settings", "com.tcl.settings.view.BluetoothPairActivity")
        };
        for (ComponentName cn : targets) {
            try {
                ctx.startActivity(new Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (ActivityNotFoundException | SecurityException ignored) {
                // Try next verified component
            }
        }
        try {
            ctx.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            return false;
        }
    }

    private static void adjustVolume(Context ctx, int direction) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            am.adjustVolume(direction, AudioManager.FLAG_SHOW_UI);
        }
    }

    private static boolean isInstalled(Context ctx, String pkg) {
        try {
            ctx.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static AppEntry findBestApp(Context ctx, String target, double threshold) {
        List<AppEntry> apps = loadInstalledApps(ctx);
        String targetNoSpaces = target.replace(" ", "");

        AppEntry best = null;
        double bestScore = 0.0;

        for (AppEntry app : apps) {
            if (app.packageName.equals(ctx.getPackageName())) continue;
            if (app.normalized.equals(target) || app.normalized.replace(" ", "").equals(targetNoSpaces)) {
                return app;
            }
            double score = similarity(target, app.normalized);
            double compactScore = similarity(targetNoSpaces, app.normalized.replace(" ", ""));
            double max = Math.max(score, compactScore);
            if (max > bestScore) {
                bestScore = max;
                best = app;
            }
        }
        return bestScore >= threshold ? best : null;
    }

    private static List<AppEntry> loadInstalledApps(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Map<String, AppEntry> byPkg = new LinkedHashMap<>();

        String[] categories = new String[]{ Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER };
        for (String cat : categories) {
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            List<ResolveInfo> list = pm.queryIntentActivities(intent, 0);
            for (ResolveInfo ri : list) {
                String pkg = ri.activityInfo.packageName;
                if (byPkg.containsKey(pkg)) continue;
                CharSequence cs = ri.loadLabel(pm);
                String label = cs == null ? pkg : cs.toString().trim();
                byPkg.put(pkg, new AppEntry(pkg, label, normalize(label)));
            }
        }
        return new ArrayList<>(byPkg.values());
    }

    private static String extractPlayQuery(String norm) {
        String s = stripTrailingPolite(norm);
        for (String verb : PLAY_VERBS) {
            if (s.startsWith(verb + " ")) {
                return stripTrailingPolite(s.substring(verb.length() + 1).trim());
            }
        }
        for (String verb : PLAY_VERBS) {
            if (s.endsWith(" " + verb)) {
                return stripTrailingPolite(s.substring(0, s.length() - verb.length() - 1).trim());
            }
        }
        return null;
    }

    private static String stripTrailingPolite(String s) {
        String out = s.trim();
        boolean changed = true;
        while (changed && !out.isEmpty()) {
            changed = false;
            for (String w : TRAILING_POLITE) {
                if (out.endsWith(" " + w)) {
                    out = out.substring(0, out.length() - w.length() - 1).trim();
                    changed = true;
                }
            }
        }
        return out;
    }

    private static boolean endsWithAny(String s, String... suffixes) {
        String trimmed = stripTrailingPolite(s);
        for (String suf : suffixes) {
            if (trimmed.endsWith(suf)) return true;
        }
        return false;
    }

    private static String stripFillerVerbs(String norm) {
        String[] parts = norm.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty() || FILLER_VERBS.contains(p)) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(p);
        }
        return sb.toString();
    }

    private static String stripKeywords(String norm, String... words) {
        Set<String> drop = new HashSet<>(Arrays.asList(words));
        String[] parts = norm.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty() || drop.contains(p)) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(p);
        }
        return sb.toString();
    }

    private static boolean containsAny(String norm, String... phrases) {
        for (String p : phrases) {
            if (norm.contains(p)) return true;
        }
        return false;
    }

    private static boolean isExactOrVerbPhrase(String norm, String... targets) {
        String stripped = stripFillerVerbs(norm);
        for (String t : targets) {
            if (norm.equals(t) || stripped.equals(t)) return true;
        }
        return false;
    }

    /** Keep Unicode letters (\p{L}), combining marks (\p{M} for Devanagari matras), digits (\p{N}), and spaces. */
    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{M}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static double similarity(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        int dist = levenshtein(a, b);
        int maxLen = Math.max(a.length(), b.length());
        return 1.0 - ((double) dist / (double) maxLen);
    }

    private static int levenshtein(String a, String b) {
        int m = a.length();
        int n = b.length();
        int[] prev = new int[n + 1];
        int[] curr = new int[n + 1];
        for (int j = 0; j <= n; j++) prev[j] = j;
        for (int i = 1; i <= m; i++) {
            curr[0] = i;
            for (int j = 1; j <= n; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(
                        Math.min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost
                );
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[n];
    }
}
