package ir.gapchat.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The usage plans of the app.
 *
 * <p>There is a free plan that needs no activation, and three paid plans
 * (plus, pro and ultra) that are unlocked with an activation code. Every paid
 * plan comes in three durations: one day, one week and one month. A code is
 * fifteen characters long, is bound to the device it was made for and can be
 * used once.</p>
 */
final class Plans {
    static final String FREE = "free", PLUS = "plus", PRO = "pro", ULTRA = "ultra";
    static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final String DEVICE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final String PREFIX_PLUS = "PLS", PREFIX_PRO = "PRO", PREFIX_ULTRA = "ULT";
    static final long DAY = 24L * 60 * 60 * 1000;
    static final long WEEK = 7 * DAY;
    static final long MONTH = 30 * DAY;

    private final Context context;
    private final SharedPreferences prefs;
    private final String salt;
    private final List<String> freeModels = new ArrayList<>();
    private final List<String> plusModels = new ArrayList<>();
    private final int freeLimit, freeWindowHours, plusLimit, plusWindowHours, proLimit, proWindowHours, ultraLimit, ultraWindowHours;

    Plans(Context context) {
        this.context = context.getApplicationContext();
        prefs = this.context.getSharedPreferences("licence", Context.MODE_PRIVATE);
        String loadedSalt = "ead-2026";
        int loadedFreeLimit = 15, loadedFreeWindow = 24;
        int loadedPlusLimit = 15, loadedPlusWindow = 6;
        int loadedProLimit = 30, loadedProWindow = 6;
        int loadedUltraLimit = 100, loadedUltraWindow = 6;
        try (java.io.InputStream in = this.context.getAssets().open("plans.json")) {
            JSONObject data = new JSONObject(new String(GapApi.readLimited(in, 200000), StandardCharsets.UTF_8));
            loadedSalt = data.optString("salt", loadedSalt);
            loadedFreeLimit = data.optInt("freeDailyLimit", loadedFreeLimit);
            loadedFreeWindow = data.optInt("freeWindowHours", loadedFreeWindow);
            loadedPlusLimit = data.optInt("plusDailyLimit", loadedPlusLimit);
            loadedPlusWindow = data.optInt("plusWindowHours", loadedPlusWindow);
            loadedProLimit = data.optInt("proDailyLimit", loadedProLimit);
            loadedProWindow = data.optInt("proWindowHours", loadedProWindow);
            loadedUltraLimit = data.optInt("ultraDailyLimit", loadedUltraLimit);
            loadedUltraWindow = data.optInt("ultraWindowHours", loadedUltraWindow);
            for (String name : data.optString("freeModels", "").split(",")) {
                if (!name.trim().isEmpty()) freeModels.add(name.trim());
            }
            for (String name : data.optString("plusModels", "").split(",")) {
                if (!name.trim().isEmpty()) plusModels.add(name.trim());
            }
        } catch (Exception ignored) { }
        salt = loadedSalt;
        freeLimit = loadedFreeLimit;
        freeWindowHours = loadedFreeWindow;
        plusLimit = loadedPlusLimit;
        plusWindowHours = loadedPlusWindow;
        proLimit = loadedProLimit;
        proWindowHours = loadedProWindow;
        ultraLimit = loadedUltraLimit;
        ultraWindowHours = loadedUltraWindow;
        if (freeModels.isEmpty()) freeModels.add(GapApi.DEFAULT_MODEL);
    }

    // ----------------------------------------------------------------- plan

    /** The active plan; falls back to free once the paid plan has expired. */
    String tier() {
        String stored = prefs.getString("tier", FREE);
        if (!PLUS.equals(stored) && !PRO.equals(stored) && !ULTRA.equals(stored)) return FREE;
        if (expiryMillis() <= System.currentTimeMillis()) {
            prefs.edit().remove("tier").remove("expiry").apply();
            return FREE;
        }
        return stored;
    }

    void setTier(String tier, long expiresAt) {
        prefs.edit().putString("tier", tier).putLong("expiry", expiresAt).apply();
    }

    long expiryMillis() { return prefs.getLong("expiry", 0); }

    boolean isPlus() { return PLUS.equals(tier()); }
    boolean isPro() { return PRO.equals(tier()); }
    boolean isUltra() { return ULTRA.equals(tier()); }
    boolean isPaid() { return !FREE.equals(tier()); }

    String label() {
        String value = tier();
        if (ULTRA.equals(value)) return "اولترا";
        if (PRO.equals(value)) return "پرو";
        if (PLUS.equals(value)) return "پلاس";
        return "رایگان";
    }

    /** How long the active plan still has, in Persian words. */
    String remainingText() {
        long ms = expiryMillis() - System.currentTimeMillis();
        if (ms <= 0) return "";
        long minutes = ms / 60000L;
        long hours = minutes / 60L;
        long days = hours / 24L;
        if (days >= 1) return days + " روز و " + (hours % 24) + " ساعت";
        if (hours >= 1) return hours + " ساعت و " + (minutes % 60) + " دقیقه";
        long seconds = (ms - minutes * 60000L) / 1000L;
        return Math.max(1, minutes) + " دقیقه و " + Math.max(0, seconds) + " ثانیه";
    }

    // -------------------------------------------------------------- budget

    int limit() {
        String value = tier();
        if (ULTRA.equals(value)) return ultraLimit;
        if (PRO.equals(value)) return proLimit;
        if (PLUS.equals(value)) return plusLimit;
        return freeLimit;
    }

    int windowHours() {
        String value = tier();
        if (ULTRA.equals(value)) return ultraWindowHours;
        if (PRO.equals(value)) return proWindowHours;
        if (PLUS.equals(value)) return plusWindowHours;
        return freeWindowHours;
    }

    private List<Long> stamps() {
        List<Long> list = new ArrayList<>();
        String raw = prefs.getString("stamps", "");
        for (String part : raw.split(",")) {
            if (part.isEmpty()) continue;
            try { list.add(Long.parseLong(part)); } catch (Exception ignored) { }
        }
        return list;
    }

    private void saveStamps(List<Long> list) {
        StringBuilder sb = new StringBuilder();
        for (Long value : list) {
            if (sb.length() > 0) sb.append(',');
            sb.append(value);
        }
        prefs.edit().putString("stamps", sb.toString()).apply();
    }

    int usedToday() {
        long cutoff = System.currentTimeMillis() - windowHours() * 3600000L;
        int count = 0;
        for (long stamp : stamps()) if (stamp > cutoff) count++;
        return count;
    }

    int remaining() { return Math.max(0, limit() - usedToday()); }

    boolean consume() {
        long now = System.currentTimeMillis();
        long cutoff = now - windowHours() * 3600000L;
        List<Long> list = new ArrayList<>();
        for (long stamp : stamps()) if (stamp > cutoff) list.add(stamp);
        if (list.size() >= limit()) return false;
        list.add(now);
        while (list.size() > 200) list.remove(0);
        saveStamps(list);
        return true;
    }

    // -------------------------------------------------------------- models

    List<String> allowedModels(List<String> catalog) {
        if (isPro() || isUltra()) return new ArrayList<>(catalog);
        Set<String> allowed = new LinkedHashSet<>(isPlus() ? plusModels : freeModels);
        List<String> result = new ArrayList<>();
        for (String model : catalog) if (allowed.contains(model)) result.add(model);
        for (String model : allowed) if (!result.contains(model)) result.add(model);
        return result;
    }

    boolean canUse(String model) { return isPro() || isUltra() || allowedModels(java.util.Collections.emptyList()).contains(model); }

    // -------------------------------------------------------------- device

    /** A short code that identifies this device, shown to the user before activation. */
    String deviceCode() {
        String androidId = "";
        try {
            androidId = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
        } catch (Exception ignored) { }
        if (androidId == null) androidId = "";
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((salt + "|device|" + androidId).getBytes(StandardCharsets.UTF_8));
            return deviceCode(hash, 8);
        } catch (Exception e) {
            return "EAD00000";
        }
    }

    /** The device code uses upper case letters only, so it is never mistyped. */
    private static String deviceCode(byte[] hash, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; sb.length() < length && i < hash.length; i++) {
            sb.append(DEVICE_ALPHABET.charAt((hash[i] & 0xff) % DEVICE_ALPHABET.length()));
        }
        while (sb.length() < length) sb.append('0');
        return sb.toString();
    }

    // --------------------------------------------------------------- codes

    static final class Activation {
        final boolean ok;
        final String tier;
        final long expiresAt;
        final String message;
        Activation(boolean ok, String tier, long expiresAt, String message) {
            this.ok = ok; this.tier = tier; this.expiresAt = expiresAt; this.message = message;
        }
    }

    /**
     * Validates an activation code and unlocks the plan it carries.
     * The layout is three letters of the plan, one letter of the duration
     * (R for a day, W for a week, M for a month), five random characters and
     * six characters of the signature.
     */
    Activation activate(String raw) {
        String code = raw == null ? "" : raw.trim().replace(" ", "").replace("\u200c", "");
        if (code.length() != 15) return new Activation(false, null, 0, "کد باید ۱۵ نویسه باشد.");
        for (int i = 0; i < code.length(); i++) {
            if (ALPHABET.indexOf(code.charAt(i)) < 0) return new Activation(false, null, 0, "کد شامل نویسهٔ نامعتبر است.");
        }
        String tier = tierFor(code.substring(0, 3).toUpperCase(Locale.ROOT));
        if (tier == null) return new Activation(false, null, 0, "سطح داخل کد شناخته نشد.");
        char duration = code.charAt(3);
        long millis = durationMillis(duration);
        if (millis == 0) return new Activation(false, null, 0, "مدت اعتبار داخل کد شناخته نشد.");
        String serial = code.substring(4, 9);
        String signature = code.substring(9, 15);
        if (!signatureMatches(serial, prefixOf(tier), duration, signature)) {
            return new Activation(false, null, 0, "امضای کد نمی‌خواند: کد را با همین «کد دستگاه» (۸ کاراکتر) ساخته‌اید؟ اگر کد را برای گوشی دیگری ساخته‌اید، در آن گوشی کار می‌کند.");
        }
        Set<String> used = usedCodes();
        if (used.contains(code)) return new Activation(false, null, 0, "این کد قبلاً استفاده شده است.");
        used.add(code);
        prefs.edit().putString("used", String.join(",", used)).apply();
        long expiresAt = System.currentTimeMillis() + millis;
        setTier(tier, expiresAt);
        return new Activation(true, tier, expiresAt, "سطح " + labelOf(tier) + " فعال شد.");
    }

    static long durationMillis(char duration) {
        if (duration == 'W') return WEEK;
        if (duration == 'M') return MONTH;
        if (duration == 'R') return DAY;
        return 0;
    }

    private Set<String> usedCodes() {
        Set<String> set = new LinkedHashSet<>();
        String raw = prefs.getString("used", "");
        for (String part : raw.split(",")) if (!part.isEmpty()) set.add(part);
        return set;
    }

    private static String tierFor(String part) {
        if (PREFIX_PLUS.equals(part)) return PLUS;
        if (PREFIX_PRO.equals(part)) return PRO;
        if (PREFIX_ULTRA.equals(part)) return ULTRA;
        return null;
    }

    private static String prefixOf(String tier) {
        if (ULTRA.equals(tier)) return PREFIX_ULTRA;
        if (PRO.equals(tier)) return PREFIX_PRO;
        return PREFIX_PLUS;
    }

    private static String labelOf(String tier) {
        if (ULTRA.equals(tier)) return "اولترا";
        if (PRO.equals(tier)) return "پرو";
        if (PLUS.equals(tier)) return "پلاس";
        return "رایگان";
    }

    /** Accepts the device code as typed, and also in upper or lower case. */
    private boolean signatureMatches(String serial, String tier, char duration, String signature) {
        String device = deviceCode();
        if (sign(serial, tier, duration, device).equals(signature)) return true;
        if (sign(serial, tier, duration, device.toUpperCase(Locale.ROOT)).equals(signature)) return true;
        if (sign(serial, tier, duration, device.toLowerCase(Locale.ROOT)).equals(signature)) return true;
        return false;
    }

    /** Six characters of the signature over plan, duration, device code and serial. */
    private String sign(String serial, String tier, char duration, String device) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(salt.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String message = tier + "|" + duration + "|" + device + "|" + serial;
            byte[] hash = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            return base62(hash, 6);
        } catch (Exception e) {
            return "000000";
        }
    }

    private static String base62(byte[] hash, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; sb.length() < length && i < hash.length; i++) {
            sb.append(ALPHABET.charAt((hash[i] & 0xff) % ALPHABET.length()));
        }
        while (sb.length() < length) sb.append('0');
        return sb.toString();
    }
}
