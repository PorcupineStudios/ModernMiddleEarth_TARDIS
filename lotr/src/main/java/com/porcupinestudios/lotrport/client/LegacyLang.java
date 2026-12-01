package com.porcupinestudios.lotrport.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * LOTR's own text, read from the player's LOTR jar like its textures ({@link LegacyAssets}): each
 * {@code assets/lotr/lang/xx_YY.lang} (1.7.10's {@code key=value} lines) is served as
 * {@code assets/lotr/lang/xx_yy.json}, so LOTR's keys ({@code lotr.gui.fellowships.title}...) translate in every
 * language it had, with none of its text in this mod. Our own lang files load after it and win where both have a key.
 */
public final class LegacyLang {
    public static final String NAMESPACE = "lotr";
    static final String JAR_DIR = "assets/lotr/lang/";
    /** 1.7.10 used Java's formatter; 1.21.1's translations only know %s and %n$s. */
    private static final Pattern FORMAT = Pattern.compile("%(\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?([a-zA-Z%])");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private LegacyLang() {}

    /** {@code assets/lotr/lang/en_US.lang} -> {@code assets/lotr/lang/en_us.json}. */
    static String ourPath(String jarPath) {
        String file = jarPath.substring(JAR_DIR.length(), jarPath.length() - ".lang".length());
        return JAR_DIR + file.toLowerCase(Locale.ROOT) + ".json";
    }

    /** A {@code .lang} file's bytes as a 1.21.1 lang JSON file's bytes. */
    public static byte[] toJson(byte[] lang) {
        JsonObject out = new JsonObject();
        String text = new String(lang, StandardCharsets.UTF_8);
        if (text.startsWith("﻿")) {
            text = text.substring(1);
        }
        for (String line : text.split("\r?\n")) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            out.addProperty(line.substring(0, eq).trim(), convert(line.substring(eq + 1)));
        }
        return GSON.toJson(out).getBytes(StandardCharsets.UTF_8);
    }

    /** {@code %d}, {@code %2$d}, {@code %.1f}... become {@code %s} / {@code %2$s}; {@code %%} stays. */
    static String convert(String value) {
        Matcher m = FORMAT.matcher(value);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String conv = m.group(2);
            String rep = conv.equals("%") ? "%%" : "%" + (m.group(1) == null ? "" : m.group(1)) + "s";
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
