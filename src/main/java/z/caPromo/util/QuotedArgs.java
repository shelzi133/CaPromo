package z.caPromo.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class QuotedArgs {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("\"([^\"]*)\"|(\\S+)");

    private QuotedArgs() {
    }

    public static List<String> parse(String label, String[] rawArgs) {
        String joined = String.join(" ", rawArgs);
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(joined);
        while (matcher.find()) {
            if (matcher.group(1) != null) {
                tokens.add(matcher.group(1));
            } else {
                tokens.add(matcher.group(2));
            }
        }
        return tokens;
    }

    public static List<String> splitList(String value, String delimiter) {
        List<String> result = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return result;
        }
        for (String part : value.split(Pattern.quote(delimiter))) {
            if (!part.isBlank()) {
                result.add(part.trim());
            }
        }
        return result;
    }
}
