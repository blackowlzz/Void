package ac.voidac.utils.anticheat;

import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.NotNull;

import java.math.BigInteger;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@UtilityClass
public class SemanticVersion {
    private static final Pattern PRE_RELEASE_PART = Pattern.compile("[0-9]+|[a-z]+");

    public @NotNull OptionalInt compare(@NotNull String first, @NotNull String second) {
        int[] left = parse(first);
        int[] right = parse(second);
        if (left == null || right == null) return OptionalInt.empty();
        for (int i = 0; i < left.length; i++) {
            if (left[i] != right[i]) return OptionalInt.of(Integer.compare(left[i], right[i]));
        }
        return OptionalInt.of(comparePreReleases(preRelease(first), preRelease(second)));
    }

    public boolean isPreRelease(@NotNull String version) {
        return !preRelease(version).isEmpty();
    }

    private String preRelease(String version) {
        String withoutBuild = version.trim().split("\\+", 2)[0];
        int separator = withoutBuild.indexOf('-');
        return separator < 0 ? "" : withoutBuild.substring(separator + 1).toLowerCase(Locale.ROOT);
    }

    private int comparePreReleases(String first, String second) {
        if (first.isEmpty() || second.isEmpty()) return Boolean.compare(first.isEmpty(), second.isEmpty());
        Matcher left = PRE_RELEASE_PART.matcher(first);
        Matcher right = PRE_RELEASE_PART.matcher(second);
        while (true) {
            boolean hasLeft = left.find();
            boolean hasRight = right.find();
            if (!hasLeft || !hasRight) return Boolean.compare(hasLeft, hasRight);
            int result = comparePart(left.group(), right.group());
            if (result != 0) return result;
        }
    }

    private int comparePart(String first, String second) {
        boolean firstNumeric = Character.isDigit(first.charAt(0));
        boolean secondNumeric = Character.isDigit(second.charAt(0));
        if (firstNumeric && secondNumeric) return new BigInteger(first).compareTo(new BigInteger(second));
        if (firstNumeric != secondNumeric) return firstNumeric ? -1 : 1;
        return Integer.signum(first.compareTo(second));
    }

    private int[] parse(String version) {
        String core = version.trim().split("[-+]")[0];
        if (core.isEmpty()) return null;
        String[] parts = core.split("\\.");
        int[] numbers = new int[3];
        for (int i = 0; i < numbers.length && i < parts.length; i++) {
            try {
                numbers[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException exception) {
                return null;
            }
            if (numbers[i] < 0) return null;
        }
        return numbers;
    }
}
