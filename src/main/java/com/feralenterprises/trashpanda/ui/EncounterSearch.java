package com.feralenterprises.trashpanda.ui;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;

/** Player search terms only. Never use nicknames to match loot or account evidence. */
final class EncounterSearch
{
    private static final Map<String, String> ALIASES = Map.ofEntries(
        Map.entry("bandos", "General Graardor"), Map.entry("sara", "Commander Zilyana"),
        Map.entry("zily", "Commander Zilyana"), Map.entry("zammy", "K'ril Tsutsaroth"),
        Map.entry("zamorak", "K'ril Tsutsaroth"), Map.entry("arma", "Kree'arra"),
        Map.entry("armadyl", "Kree'arra"), Map.entry("ggs", "Grotesque Guardians"),
        Map.entry("dawn", "Grotesque Guardians"), Map.entry("dusk", "Grotesque Guardians"),
        Map.entry("tds", "Tormented Demon"), Map.entry("demonics", "Demonic Gorilla"),
        Map.entry("thermy", "Thermonuclear smoke devil"), Map.entry("dharok", "Barrows"),
        Map.entry("ahrim", "Barrows"), Map.entry("dks", "Dagannoth "));

    private EncounterSearch() {}

    static int rank(String name, String words, String compact)
    {
        String flat = words.replace(" ", "");
        String initials = initials(words);
        String alias = ALIASES.get(compact);
        if (compact.isEmpty() || flat.equals(compact) || initials.equals(compact) ||
            alias != null && name.startsWith(alias)) return 0;
        return flat.contains(compact) || compact.length() > 1 && initials.startsWith(compact) ? 1 : 2;
    }

    static String searchKey(String value)
    {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
            .replace("-", " ").replaceAll("\\p{M}+", "").replaceAll("[^a-z0-9 ]", "")
            .strip().replaceAll(" +", " ");
    }

    private static String initials(String words)
    {
        StringBuilder key = new StringBuilder();
        for (String word : words.split(" ")) if (!word.isEmpty()) key.append(word.charAt(0));
        return key.toString();
    }
}
