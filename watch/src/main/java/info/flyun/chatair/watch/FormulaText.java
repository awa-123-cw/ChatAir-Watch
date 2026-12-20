package info.flyun.chatair.watch;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Delimiters are removed here, so the native and typeset answers have the same boundaries. */
final class FormulaText {
    static final class Part {
        final String kind, text;

        Part(String kind, String text) {
            this.kind = kind;
            this.text = text;
        }
    }

    final List<Part> parts = new ArrayList<>();
    final int formulaCount;

    FormulaText(String input) {
        formulaCount = scan(input == null ? "" : input, parts);
    }

    // Parse each message independently so a stray delimiter cannot span speakers.
    FormulaText(List<WatchStore.Turn> turns, int first) {
        this(turns,first,null);
    }

    FormulaText(List<WatchStore.Turn> turns, int first, String lastQuestion) {
        int count = 0;
        for (WatchStore.Turn turn : turns) {
            parts.add(new Part("user", "我 · 第 " + first++ + " 轮"));
            count += scan(turn.question, parts);
            parts.add(new Part("assistant", turn.partial ? turn.speaker+" · 部分回答" : turn.speaker));
            count += scan(turn.body, parts);
        }
        if(lastQuestion!=null){
            parts.add(new Part("user","我 · 第 "+first+" 轮"));
            count+=scan(lastQuestion,parts);
        }
        formulaCount = count;
    }

    static boolean containsMath(String input) {
        return input != null && scan(input, null) > 0;
    }

    // Preview only the text channel. Never build a WebView for an unfinished stream.
    static String preview(String input) {
        return new Stream().preview(input);
    }

    /** One growing reply. Commit only complete delimiters with a lookahead character.
     * A trailing dollar sign may still become the start of a second price. */
    static final class Stream {
        private final List<Part> fragments=new ArrayList<>();
        private final StringBuilder text=new StringBuilder();
        private int offset,stableLength,commit;
        String preview(String input){
            if(offset==0 && input.indexOf('$')<0 && input.indexOf('\\')<0)return input;
            fragments.clear();commit=0;
            text.setLength(stableLength);
            scan(input,fragments,this);
            for(int i=0;i<fragments.size();i++){
                Part p=fragments.get(i);
                if("inline".equals(p.kind) || "block".equals(p.kind))
                    text.append(p.text.length()<=192?readable(p.text):"〔公式〕");
                else text.append(p.text);
                if(i+1==commit)stableLength=text.length();
            }
            return text.toString();
        }
    }

    private static int scan(String s, List<Part> out) {
        return scan(s,out,null);
    }

    private static int scan(String s, List<Part> out, Stream stream) {
        boolean streaming=stream!=null;
        int first = streaming?stream.offset:0, count = 0;
        for (int i = first; i < s.length();) {
            int start, end, next;
            String kind;
            char c = s.charAt(i);
            if (c == '`') {
                String fence = s.startsWith("```", i) ? "```" : "`";
                start = i + fence.length();
                end = s.indexOf(fence, start);
                if (end < 0) break;
                next = end + fence.length();
                kind = fence.length() == 3 ? "pre" : "code";
                if ("pre".equals(kind)) {
                    int line = s.indexOf('\n', start);
                    if (line >= 0 && line < end) start = line + 1;
                }
            } else if (s.startsWith("\\ce{", i) || s.startsWith("\\pu{", i)) {
                start = i;
                int depth = 1;
                end = i + 4;
                while (end < s.length() && depth > 0) {
                    char b = s.charAt(end++);
                    if (b == '\\') end++;
                    else if (b == '{') depth++;
                    else if (b == '}') depth--;
                }
                if (depth != 0) {
                    if(streaming){
                        out.add(new Part("text",s.substring(first,i)+"…"));
                        return count;
                    }
                    break;
                }
                next = end;
                kind = "inline";
            } else if (c == '$' || s.startsWith("\\(", i) || s.startsWith("\\[", i)) {
                String close = c == '$' ? (s.startsWith("$$", i) ? "$$" : "$")
                        : s.charAt(i + 1) == '(' ? "\\)" : "\\]";
                start = i + close.length();
                end = closing(s, start, close);
                if (streaming && end < 0 && (!"$".equals(close) || start==s.length()
                        || s.indexOf('\n',start)<0 && (!Character.isDigit(s.charAt(start))
                        || s.indexOf('\\',start)>=0 || s.indexOf('=',start)>=0))) {
                    out.add(new Part("text",s.substring(first,i)+"…"));
                    return count;
                }
                if (end <= start || s.substring(start, end).trim().isEmpty()) {
                    i = start;
                    continue;
                }
                next = end + close.length();
                kind = "$$".equals(close) || "\\]".equals(close) ? "block" : "inline";
            } else {
                i += c == '\\' ? 2 : 1;
                continue;
            }

            if ("inline".equals(kind) || "block".equals(kind)) {
                if (out == null) return 1;
                count++;
            }
            if (out != null) {
                if (i > first) out.add(new Part("text", s.substring(first, i)));
                out.add(new Part(kind, s.substring(start, end)));
                if(streaming && next<s.length()){
                    stream.offset=next;stream.commit=out.size();
                }
            }
            first = i = next;
        }
        if (out != null && first < s.length()) out.add(new Part("text", s.substring(first)));
        return count;
    }

    private static int closing(String s, int start, String close) {
        boolean dollar = "$".equals(close);
        for (int i = start; i < s.length(); i++) {
            if (dollar && s.charAt(i) == '\n') return -1;
            if (s.startsWith(close, i)) {
                // A second price, e.g. "$5 to $10", isn't the end of an equation.
                if (dollar && i + 1 < s.length() && Character.isDigit(s.charAt(i + 1))
                        && Character.isWhitespace(s.charAt(i - 1))) return -1;
                return i;
            }
            if (s.charAt(i) == '\\') i++;
        }
        return -1;
    }

    String plain() {
        StringBuilder answer = new StringBuilder();
        for (Part p : parts) {
            if ("user".equals(p.kind) || "assistant".equals(p.kind)) {
                if (answer.length()>0) answer.append("\n\n");
                answer.append(p.text).append('\n');
            } else if ("text".equals(p.kind)) {
                answer.append(p.text.replace("**", "").replace("\\$", "$"));
            } else if ("inline".equals(p.kind) || "block".equals(p.kind)) {
                answer.append(readable(p.text));
            } else {
                answer.append(p.text);
            }
        }
        return answer.toString();
    }

    // Android's ICU regex parser requires escaped closing braces, unlike desktop java.util.regex.
    private static final Pattern FRACTION = Pattern.compile("\\\\[dt]?frac\\{([^{}]*)\\}\\{([^{}]*)\\}");
    private static final Pattern ROOT = Pattern.compile("\\\\sqrt\\{([^{}]*)\\}");
    private static final Pattern WRAPPER = Pattern.compile("\\\\(?:mathrm|text|mathbf|ce|pu)\\{([^{}]*)\\}");
    private static final Pattern EXPONENT = Pattern.compile("([_^])(?:\\{([+0-9-]+)\\}|([0-9]))");
    private static final Pattern CHEMICAL = Pattern.compile("(?<=[A-Za-z)])([0-9]+)");
    private static final Pattern ION_SIGN = Pattern.compile("(?<=[A-Za-z0-9)\\]])([+-])(?=\\s|\\}$)");
    private static final Pattern GAS = Pattern.compile("\\s\\^(?=\\s|\\})");
    private static final Pattern PRECIPITATE = Pattern.compile("\\sv(?=\\s|\\})");
    private static final Pattern SUBSCRIPT_K = Pattern.compile("_(?:\\{k\\}|k(?![A-Za-z]))");

    /** Lightweight readable notation for devices without a WebView provider. */
    static String readable(String tex) {
        String s = tex.trim();
        boolean chemistry = s.startsWith("\\ce{");
        if (chemistry) {
            s = ION_SIGN.matcher(s).replaceAll("^{$1}");
            s = CHEMICAL.matcher(s).replaceAll("_{$1}");
            s = GAS.matcher(s).replaceAll(" ↑");
            s = PRECIPITATE.matcher(s).replaceAll(" ↓");
        }
        s = SUBSCRIPT_K.matcher(s).replaceAll("ₖ");
        s = s.replace("^{\\circ}", "°").replace("^\\circ", "°");
        Matcher powers = EXPONENT.matcher(s);
        StringBuffer value = new StringBuffer();
        while (powers.find()) {
            String alphabet = "^".equals(powers.group(1)) ? "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻" : "₀₁₂₃₄₅₆₇₈₉₊₋";
            String digits = powers.group(2) == null ? powers.group(3) : powers.group(2);
            StringBuilder replacement = new StringBuilder();
            for (int i = 0; i < digits.length(); i++) {
                replacement.append(alphabet.charAt("0123456789+-".indexOf(digits.charAt(i))));
            }
            powers.appendReplacement(value, replacement.toString());
        }
        s = powers.appendTail(value).toString();
        for (int i = 0; i < 4 && s.indexOf('{') >= 0; i++) {
            String old = s;
            s = FRACTION.matcher(s).replaceAll("($1)/($2)");
            s = ROOT.matcher(s).replaceAll("√($1)");
            s = WRAPPER.matcher(s).replaceAll("$1");
            if (old.equals(s)) break;
        }
        return s.replace("<=>", "⇌").replace("->", "→").replace("\\rightarrow", "→")
                .replace("\\left", "").replace("\\right", "").replace("\\cdot", "·")
                .replace("\\times", "×").replace("\\pi", "π").replace("\\Delta", "Δ")
                .replace("\\alpha", "α").replace("\\beta", "β").replace("\\theta", "θ")
                .replace("\\lambda", "λ").replace("\\sum", "∑").replace("\\int", "∫")
                .replace("\\pm", "±").replace("\\leq", "≤").replace("\\geq", "≥")
                .replace("\\infty", "∞").replace("\\,", " ").replace("\\$", "$");
    }
}
