package me.duncanruns.aatourneytracker.util;

import java.util.Arrays;
import java.util.Optional;
import java.util.function.Supplier;

public final class ArgUtil {
    private ArgUtil() {
    }

    public static Optional<String> getArg(String[] args, String argName) {
        String argPrefix = argName + ":";
        return Arrays.stream(args)
                .filter(s -> s.startsWith(argPrefix))
                .map(s -> s.substring(argPrefix.length()))
                .findAny();
    }

    public static <X extends Throwable> String getArg(String[] args, String argName, Supplier<? extends X> exceptionSupplier) throws X {
        String argPrefix = argName + ":";
        return Arrays.stream(args)
                .filter(s -> s.startsWith(argPrefix))
                .map(s -> s.substring(argPrefix.length()))
                .findAny()
                .orElseThrow(exceptionSupplier);
    }

    public static <X extends Throwable> String getArg(String[] args, String argName, String defaultValue) throws X {
        String argPrefix = argName + ":";
        return Arrays.stream(args)
                .filter(s -> s.startsWith(argPrefix))
                .map(s -> s.substring(argPrefix.length()))
                .findAny()
                .orElse(defaultValue);
    }
}
