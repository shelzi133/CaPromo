package z.caPromo.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TimeUtils {

    private static final Pattern TIME_PATTERN = Pattern.compile("(\\d+)([mhd])");

    private TimeUtils() {
    }

    public static long parseToMillis(String input) {
        if (input == null || input.equalsIgnoreCase("-1") || input.equalsIgnoreCase("permanent")) {
            return -1L;
        }
        Matcher matcher = TIME_PATTERN.matcher(input.toLowerCase());
        long totalMillis = 0L;
        boolean found = false;
        while (matcher.find()) {
            found = true;
            long value = Long.parseLong(matcher.group(1));
            String unit = matcher.group(2);
            switch (unit) {
                case "m" -> totalMillis += value * 60_000L;
                case "h" -> totalMillis += value * 3_600_000L;
                case "d" -> totalMillis += value * 86_400_000L;
                default -> {
                }
            }
        }
        if (!found) {
            throw new IllegalArgumentException("Invalid time format: " + input);
        }
        return totalMillis;
    }

    public static String formatRemaining(long millis) {
        if (millis < 0) {
            return "-1";
        }
        long days = millis / 86_400_000L;
        millis %= 86_400_000L;
        long hours = millis / 3_600_000L;
        millis %= 3_600_000L;
        long minutes = millis / 60_000L;
        StringBuilder builder = new StringBuilder();
        if (days > 0) {
            builder.append(days).append("d");
        }
        if (hours > 0) {
            builder.append(hours).append("h");
        }
        if (minutes > 0 || builder.isEmpty()) {
            builder.append(minutes).append("m");
        }
        return builder.toString();
    }
}
