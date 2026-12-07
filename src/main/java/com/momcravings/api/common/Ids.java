package com.momcravings.api.common;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Predicate;

/** Ids, slugs and reference numbers in the same formats the frontend mock backend used. */
public final class Ids {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyz".toCharArray();

    private Ids() {}

    /** e.g. newId("f-") = "f-k3j9x0q2ma7d". */
    public static String newId(String prefix) {
        StringBuilder sb = new StringBuilder(prefix);
        for (int i = 0; i < 12; i++) {
            sb.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }

    /** e.g. "ENQ-20261202-4821". */
    public static String referenceNumber(String prefix, LocalDate date) {
        return prefix + "-" + date.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + (1000 + RANDOM.nextInt(9000));
    }

    /** Same rules as the frontend's slugify(). */
    public static String slugify(String text) {
        return text.toLowerCase(Locale.ROOT).trim().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }

    /** slugify(name), suffixed with -2, -3, ... until {@code taken} returns false. */
    public static String uniqueSlug(String name, String fallback, Predicate<String> taken) {
        String base = slugify(name);
        if (base.isEmpty()) {
            base = fallback;
        }
        String slug = base;
        for (int n = 2; taken.test(slug); n++) {
            slug = base + "-" + n;
        }
        return slug;
    }
}
