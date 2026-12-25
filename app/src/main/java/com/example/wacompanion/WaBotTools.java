package com.example.wacompanion;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Outils hors ligne de WA-Bot, adaptés de TaskBotTools (Claude)
 * et fusionnés avec les conversions déjà présentes en 2.3.
 * Calculs avec parenthèses et priorités, pourcentages,
 * conversions, explications étape par étape sur demande.
 */
final class WaBotTools {

    static final class Result {
        final String text;
        final boolean explained;

        Result(String text, boolean explained) {
            this.text = text;
            this.explained = explained;
        }
    }

    private WaBotTools() {
    }

    static Result handle(String message, String normalized) {
        String raw = message == null ? "" : message;
        String n = normalized == null ? "" : normalized;
        boolean explain = WaBotText.containsAny(" " + n + " ",
                " explique ", " detaille ", " etape par etape ",
                " comment tu calcules ", " comment tu trouves ",
                " montre le calcul ", " montre ton raisonnement ",
                " reflechis ");
        String math = mathText(raw);

        Result percent = handlePercent(math, n, explain);
        if (percent != null) return percent;

        Result conversion = handleConversion(math, n, explain);
        if (conversion != null) return conversion;

        return handleCalculation(raw, math, n, explain);
    }

    /** Minuscules sans accents, mais symboles mathématiques gardés. */
    private static String mathText(String raw) {
        String text = Normalizer.normalize(raw, Normalizer.Form.NFD);
        text = text.replaceAll("\\p{M}", "");
        return text.toLowerCase(Locale.ROOT).replace('’', '\'');
    }

    // ----------------------------------------------------------
    // Pourcentages
    // ----------------------------------------------------------

    private static Result handlePercent(String math, String normalized,
                                        boolean explain) {
        Matcher matcher = Pattern.compile(
                "(-?\\d+(?:[.,]\\d+)?)\\s*(?:%|pour\\s*cent)\\s+de\\s+"
                        + "(-?\\d+(?:[.,]\\d+)?)")
                .matcher(math);
        if (matcher.find()) {
            double percent = parse(matcher.group(1));
            double base = parse(matcher.group(2));
            double result = base * percent / 100.0;
            if (explain) {
                return new Result("🧠 Je réfléchis :\n"
                        + "1. 1 % de " + fmt(base) + " = "
                        + fmt(base / 100.0) + ".\n"
                        + "2. " + fmt(percent) + " % = " + fmt(percent)
                        + " × " + fmt(base / 100.0) + ".\n"
                        + "3. Ça fait " + fmt(result) + ". 🧮", true);
            }
            return new Result(fmt(percent) + " % de " + fmt(base)
                    + " = " + fmt(result) + ". 🧮", false);
        }

        // « augmenter 100 de 20 % », « 100 + 20 % », « réduire 80 de 10 % »
        matcher = Pattern.compile(
                "(augmenter|augmente|reduire|reduis|diminuer|diminue|"
                        + "baisser|baisse)?\\s*"
                        + "(-?\\d+(?:[.,]\\d+)?)\\s*(?:de|\\+|-)\\s*"
                        + "(-?\\d+(?:[.,]\\d+)?)\\s*(?:%|pour\\s*cent)")
                .matcher(math);
        if (matcher.find()) {
            String verb = matcher.group(1);
            boolean signed = math.contains("+") || math.contains("-");
            if (verb == null && !signed) {
                return null;
            }
            double base = parse(matcher.group(2));
            double percent = parse(matcher.group(3));
            boolean decrease = verb != null
                    && (verb.startsWith("redui")
                    || verb.startsWith("diminu")
                    || verb.startsWith("baiss"));
            if (verb == null && math.contains("-")
                    && !math.contains("+")) {
                decrease = true;
            }
            double delta = base * percent / 100.0;
            double result = decrease ? base - delta : base + delta;
            if (explain) {
                return new Result("🧠 Je réfléchis :\n"
                        + "1. " + fmt(percent) + " % de " + fmt(base)
                        + " = " + fmt(delta) + ".\n"
                        + "2. " + (decrease ? "On soustrait" : "On ajoute")
                        + " : " + fmt(base)
                        + (decrease ? " − " : " + ") + fmt(delta)
                        + " = " + fmt(result) + ". 🧮", true);
            }
            return new Result(fmt(base) + (decrease ? " − " : " + ")
                    + fmt(percent) + " % = " + fmt(result) + ". 🧮",
                    false);
        }
        return null;
    }

    // ----------------------------------------------------------
    // Conversions
    // ----------------------------------------------------------

    // symbole, nom, famille, facteur vers l'unité de base
    private static final String[][] UNITS = {
            {"mm", "millimètres", "longueur", "0.001"},
            {"cm", "centimètres", "longueur", "0.01"},
            {"m", "mètres", "longueur", "1"},
            {"km", "kilomètres", "longueur", "1000"},
            {"g", "grammes", "masse", "0.001"},
            {"kg", "kilogrammes", "masse", "1"},
            {"t", "tonnes", "masse", "1000"},
            {"ml", "millilitres", "volume", "0.001"},
            {"cl", "centilitres", "volume", "0.01"},
            {"l", "litres", "volume", "1"},
            {"s", "secondes", "temps", "1"},
            {"min", "minutes", "temps", "60"},
            {"h", "heures", "temps", "3600"},
            {"j", "jours", "temps", "86400"}
    };

    private static Result handleConversion(String math,
                                           String normalized,
                                           boolean explain) {
        // Températures.
        Matcher temp = Pattern.compile(
                "(-?\\d+(?:[.,]\\d+)?)\\s*(?:degres?|°)?\\s*"
                        + "(celsius|fahrenheit|c|f)?\\s+en\\s+"
                        + "(celsius|fahrenheit|degres?)")
                .matcher(math);
        if (temp.find()) {
            double value = parse(temp.group(1));
            String from = temp.group(2);
            String to = temp.group(3);
            boolean fromCelsius = from == null || from.startsWith("c");
            boolean toFahrenheit = to.startsWith("f");
            if (toFahrenheit && fromCelsius) {
                double result = value * 9.0 / 5.0 + 32.0;
                return conversionResult(
                        fmt(value) + " °C = " + fmt(result) + " °F.",
                        "°F = °C × 9/5 + 32", value, explain);
            }
            if (!toFahrenheit && !fromCelsius) {
                double result = (value - 32.0) * 5.0 / 9.0;
                return conversionResult(
                        fmt(value) + " °F = " + fmt(result) + " °C.",
                        "°C = (°F − 32) × 5/9", value, explain);
            }
        }
        // « convertis 20 degrés », « 68 fahrenheit » sans cible.
        Matcher tempOnly = Pattern.compile(
                "(-?\\d+(?:[.,]\\d+)?)\\s*(?:degres?|°c|celsius|fahrenheit)")
                .matcher(math);
        if (tempOnly.find() && WaBotText.containsAny(normalized,
                "convert", "combien", "ca fait", "egal")) {
            double value = parse(tempOnly.group(1));
            if (math.contains("fahrenheit")) {
                double result = (value - 32.0) * 5.0 / 9.0;
                return conversionResult(
                        fmt(value) + " °F = " + fmt(result) + " °C.",
                        "°C = (°F − 32) × 5/9", value, explain);
            }
            double result = value * 9.0 / 5.0 + 32.0;
            return conversionResult(
                    fmt(value) + " °C = " + fmt(result) + " °F.",
                    "°F = °C × 9/5 + 32", value, explain);
        }

        // Unités métriques avec cible explicite.
        Matcher matcher = Pattern.compile(
                "(-?\\d+(?:[.,]\\d+)?)\\s*"
                        + "(mm|cm|km|m|kg|g|t|ml|cl|l|min|h|s|j)\\b"
                        + "\\s+en\\s+"
                        + "(mm|cm|km|m|kg|g|t|ml|cl|l|min|h|s|j)\\b")
                .matcher(math);
        if (matcher.find()) {
            double value = parse(matcher.group(1));
            String[] from = findUnit(matcher.group(2));
            String[] to = findUnit(matcher.group(3));
            if (from != null && to != null) {
                if (!from[2].equals(to[2])) {
                    return new Result("Je ne peux pas convertir des "
                            + from[1] + " en " + to[1]
                            + " : pas la même grandeur.", false);
                }
                double fromFactor = Double.parseDouble(from[3]);
                double toFactor = Double.parseDouble(to[3]);
                double result = value * fromFactor / toFactor;
                String answer = fmt(value) + " " + from[0] + " = "
                        + fmt(result) + " " + to[0] + ".";
                if (explain) {
                    return new Result("🧠 Je réfléchis :\n"
                            + "1. " + fmt(value) + " " + from[0]
                            + " = " + fmt(value * fromFactor)
                            + " en unité de base.\n"
                            + "2. ÷ " + fmt(toFactor) + " = "
                            + fmt(result) + " " + to[0] + ". 🧮",
                            true);
                }
                return new Result(answer + " 🧮", false);
            }
        }

        // Conversions courantes héritées de la 2.3, cible ou non.
        Matcher legacy = Pattern.compile(
                "(-?\\d+(?:[.,]\\d+)?)\\s*"
                        + "(kilometres|km|miles|kilos|kg|livres|"
                        + "centimetres|cm|pouces|litres|ml|"
                        + "heures|minutes|secondes|jours|semaines|"
                        + "mois|ans)\\b")
                .matcher(math);
        boolean durationPhrase = math.matches(
                ".*\\d+\\s*(km|kilometres|m|cm)\\s+en\\s+\\d+.*");
        if (legacy.find() && !durationPhrase
                && WaBotText.containsAny(normalized,
                "convert", " en ", "combien", "ca fait", "egal")) {
            double value = parse(legacy.group(1));
            String unit = legacy.group(2);
            String answer = null;
            String formula = null;
            if (unit.equals("km") || unit.equals("kilometres")) {
                answer = fmt(value) + " km = "
                        + fmt(value * 0.621371) + " miles.";
                formula = "miles = km × 0,621371";
            } else if (unit.equals("miles")) {
                answer = fmt(value) + " miles = "
                        + fmt(value * 1.60934) + " km.";
                formula = "km = miles × 1,60934";
            } else if (unit.equals("kg") || unit.equals("kilos")) {
                answer = fmt(value) + " kg = "
                        + fmt(value * 2.20462) + " livres.";
                formula = "livres = kg × 2,20462";
            } else if (unit.equals("livres")) {
                answer = fmt(value) + " livres = "
                        + fmt(value * 0.453592) + " kg.";
                formula = "kg = livres × 0,453592";
            } else if (unit.equals("cm")
                    || unit.equals("centimetres")) {
                answer = fmt(value) + " cm = "
                        + fmt(value / 2.54) + " pouces.";
                formula = "pouces = cm ÷ 2,54";
            } else if (unit.equals("pouces")) {
                answer = fmt(value) + " pouces = "
                        + fmt(value * 2.54) + " cm.";
                formula = "cm = pouces × 2,54";
            } else if (unit.equals("litres")) {
                answer = fmt(value) + " litres = "
                        + fmt(value * 1000) + " ml.";
                formula = "ml = litres × 1 000";
            } else if (unit.equals("ml")) {
                answer = fmt(value) + " ml = "
                        + fmt(value / 1000.0) + " litres.";
                formula = "litres = ml ÷ 1 000";
            } else if (unit.equals("heures")) {
                answer = fmt(value) + " h = " + fmt(value * 60)
                        + " minutes = " + fmt(value * 3600)
                        + " secondes.";
                formula = "minutes = heures × 60";
            } else if (unit.equals("minutes")) {
                answer = fmt(value) + " minutes = "
                        + fmt(value * 60) + " secondes.";
                formula = "secondes = minutes × 60";
            } else if (unit.equals("secondes")) {
                answer = fmt(value) + " secondes = "
                        + fmt(value / 60.0) + " minutes.";
                formula = "minutes = secondes ÷ 60";
            } else if (unit.equals("jours")) {
                answer = fmt(value) + " jours = "
                        + fmt(value * 24) + " heures.";
                formula = "heures = jours × 24";
            } else if (unit.equals("semaines")) {
                answer = fmt(value) + " semaines = "
                        + fmt(value * 7) + " jours.";
                formula = "jours = semaines × 7";
            } else if (unit.equals("mois")) {
                answer = fmt(value) + " mois ≈ "
                        + fmt(value * 30.44) + " jours.";
                formula = "jours ≈ mois × 30,44";
            } else if (unit.equals("ans")) {
                answer = fmt(value) + " ans ≈ "
                        + fmt(value * 365.25) + " jours.";
                formula = "jours ≈ ans × 365,25";
            }
            if (answer != null) {
                return conversionResult(answer, formula, value, explain);
            }
        }
        return null;
    }

    private static Result conversionResult(String answer, String formula,
                                           double value,
                                           boolean explain) {
        if (!explain) {
            return new Result(answer + " 🧮", false);
        }
        return new Result("🧠 Je réfléchis :\n"
                + "1. Conversion : " + formula + ".\n"
                + "2. J'applique à " + fmt(value) + ".\n"
                + "3. " + answer + " 🧮", true);
    }

    private static String[] findUnit(String symbol) {
        for (int i = 0; i < UNITS.length; i++) {
            if (UNITS[i][0].equals(symbol)) return UNITS[i];
        }
        return null;
    }

    // ----------------------------------------------------------
    // Calculs avec parenthèses et priorités
    // ----------------------------------------------------------

    private static Result handleCalculation(String raw, String math,
                                            String normalized,
                                            boolean explain) {
        String expression = extractExpression(math, normalized);
        if (expression == null) return null;
        try {
            Parser parser = new Parser(expression);
            double result = parser.parseExpression();
            parser.expectEnd();
            if (Double.isNaN(result) || Double.isInfinite(result)) {
                return new Result("Ce calcul ne donne pas un nombre "
                        + "fini, je préfère te le dire.", false);
            }
            String pretty = pretty(expression);
            if (explain) {
                StringBuilder text = new StringBuilder(
                        "🧠 Je réfléchis :\n1. Je lis : ")
                        .append(pretty).append(".\n");
                ArrayList<String> steps = parser.steps;
                int shown = Math.min(steps.size(), 6);
                for (int i = 0; i < shown; i++) {
                    text.append(i + 2).append(". ")
                            .append(steps.get(i)).append(".\n");
                }
                if (steps.size() > shown) {
                    text.append("… puis je continue dans le même "
                            + "ordre.\n");
                }
                text.append("Résultat : ").append(pretty)
                        .append(" = ").append(fmt(result))
                        .append(". 🧮");
                return new Result(text.toString(), true);
            }
            return new Result(pretty + " = " + fmt(result) + ". 🧮",
                    false);
        } catch (IllegalArgumentException e) {
            if ("division par zero".equals(e.getMessage())) {
                return new Result(explain
                        ? "🧠 Diviser par zéro ne donne aucun nombre "
                                + "stable, donc je refuse. 🤖"
                        : "Diviser par zéro, non. 🤖", explain);
            }
            if (WaBotText.containsAny(normalized, "calcule",
                    "combien font", "combien fait")) {
                return new Result("Je n'ai pas réussi à lire ce "
                        + "calcul. Exemple : « calcule 12 * (3 + 4) ».",
                        false);
            }
            return null;
        }
    }

    private static String extractExpression(String math,
                                            String normalized) {
        String text = math
                .replace('×', '*')
                .replace('÷', '/')
                .replace(',', '.')
                .replaceAll("\\bmultiplie par\\b", "*")
                .replaceAll("\\bdivise par\\b", "/")
                .replaceAll("\\bfois\\b", "*")
                .replaceAll("\\bplus\\b", "+")
                .replaceAll("\\bmoins\\b", "-")
                .replaceAll("(\\d)\\s*x\\s*(\\d)", "$1*$2");
        boolean asked = WaBotText.containsAny(normalized, "calcule",
                "calcul", "combien font", "combien fait",
                "combien ca fait", "resultat de", "egal");
        Matcher matcher = Pattern.compile("[\\d\\s.+\\-*/()]+")
                .matcher(text);
        String best = null;
        while (matcher.find()) {
            String candidate = matcher.group().trim()
                    .replaceAll("^[+*/.\\s]+", "")
                    .replaceAll("[-+*/.\\s]+$", "")
                    .trim();
            boolean hasDigit = candidate.matches(".*\\d.*");
            boolean hasOperator = candidate.contains("+")
                    || candidate.contains("-")
                    || candidate.contains("*")
                    || candidate.contains("/");
            if (!hasDigit || !hasOperator) continue;
            // Une date ou une heure déguisée n'est pas un calcul.
            if (candidate.matches("\\d{1,2}\\s*-\\s*\\d{1,2}\\s*-\\s*\\d{2,4}")) {
                continue;
            }
            if (best == null || candidate.length() > best.length()) {
                best = candidate;
            }
        }
        if (best == null) return null;
        if (!asked && !best.contains("*") && !best.contains("/")
                && !best.contains("(")) {
            // « 3 + 4 » conversationnel : seulement si la phrase
            // ressemble vraiment à une question de calcul.
            String trimmed = math.trim();
            boolean pureExpression = trimmed.matches(
                    "[\\d\\s.+\\-*/()=?]+");
            if (!pureExpression && !math.contains("=")
                    && !math.contains("?")) {
                return null;
            }
            if (!pureExpression && best.length() < 5) {
                return null;
            }
        }
        return best;
    }

    private static String pretty(String expression) {
        String text = expression.replace("*", " × ")
                .replace("/", " ÷ ")
                .replace("+", " + ")
                .replaceAll("\\s+", " ")
                .replace("( ", "(")
                .replace(" )", ")")
                .trim();
        // Espaces autour des moins binaires, sans casser les négatifs.
        text = text.replaceAll("(\\d|\\))\\s*-\\s*(\\d|\\()", "$1 − $2");
        return text.replace('.', ',');
    }

    /** Analyseur récursif : + - * / parenthèses, priorités respectées. */
    private static final class Parser {
        private final ArrayList<String> tokens = new ArrayList<String>();
        final ArrayList<String> steps = new ArrayList<String>();
        private int pos;

        Parser(String expression) {
            int i = 0;
            while (i < expression.length()) {
                char c = expression.charAt(i);
                if (Character.isWhitespace(c)) {
                    i++;
                } else if (Character.isDigit(c) || c == '.') {
                    int start = i;
                    boolean dot = false;
                    while (i < expression.length()
                            && (Character.isDigit(expression.charAt(i))
                            || (expression.charAt(i) == '.' && !dot))) {
                        if (expression.charAt(i) == '.') dot = true;
                        i++;
                    }
                    tokens.add(expression.substring(start, i));
                } else if ("+-*/()".indexOf(c) >= 0) {
                    tokens.add(String.valueOf(c));
                    i++;
                } else {
                    throw new IllegalArgumentException("caractere");
                }
            }
            if (tokens.isEmpty() || tokens.size() > 120) {
                throw new IllegalArgumentException("taille");
            }
        }

        double parseExpression() {
            double value = parseTerm();
            while (peek("+") || peek("-")) {
                String op = next();
                double right = parseTerm();
                double result = "+".equals(op)
                        ? value + right : value - right;
                addStep(value, op, right, result);
                value = result;
            }
            return value;
        }

        private double parseTerm() {
            double value = parseFactor();
            while (peek("*") || peek("/")) {
                String op = next();
                double right = parseFactor();
                double result;
                if ("/".equals(op)) {
                    if (right == 0) {
                        throw new IllegalArgumentException(
                                "division par zero");
                    }
                    result = value / right;
                } else {
                    result = value * right;
                }
                addStep(value, op, right, result);
                value = result;
            }
            return value;
        }

        private double parseFactor() {
            if (peek("-")) {
                next();
                return -parseFactor();
            }
            if (peek("+")) {
                next();
                return parseFactor();
            }
            if (peek("(")) {
                next();
                double value = parseExpression();
                if (!peek(")")) {
                    throw new IllegalArgumentException("parenthese");
                }
                next();
                return value;
            }
            String token = next();
            try {
                return Double.parseDouble(token);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("nombre");
            }
        }

        void expectEnd() {
            if (pos < tokens.size()) {
                throw new IllegalArgumentException("fin");
            }
        }

        private void addStep(double left, String op, double right,
                             double result) {
            if (steps.size() >= 12) return;
            String symbol = "*".equals(op) ? "×"
                    : "/".equals(op) ? "÷"
                    : "-".equals(op) ? "−" : "+";
            steps.add(fmt(left) + " " + symbol + " " + fmt(right)
                    + " = " + fmt(result));
        }

        private boolean peek(String expected) {
            return pos < tokens.size()
                    && tokens.get(pos).equals(expected);
        }

        private String next() {
            if (pos >= tokens.size()) {
                throw new IllegalArgumentException("fin prematuree");
            }
            return tokens.get(pos++);
        }
    }

    private static double parse(String raw) {
        return Double.parseDouble(raw.replace(',', '.'));
    }

    static String fmt(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e15) {
            return String.format(Locale.FRENCH, "%,d", (long) value)
                    .replace(' ', ' ')
                    .replace(' ', ' ');
        }
        String formatted = String.format(Locale.FRENCH, "%.4f", value);
        formatted = formatted.replaceAll("0+$", "")
                .replaceAll(",$", "");
        return formatted;
    }
}
