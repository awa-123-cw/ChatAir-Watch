package info.flyun.chatair.watch;

import org.junit.Test;

import static org.junit.Assert.*;

public class FormulaTextTest {
    @Test public void streamingCacheSurvivesEveryDelimiterSplit(){
        String answer="价格 $5 到 $10。\n先算 $x^2$，然后 \\(\\sqrt{2}\\)；\\ce{H2O}。\n"
                +"看代码 "+(char)96+"$x$"+(char)96+"。接着 $$x=\\frac{3}{2}$$，最后 \\[F=ma\\]。";
        FormulaText.Stream stream=new FormulaText.Stream();
        for(int i=1;i<=answer.length();i++){
            String prefix=answer.substring(0,i);
            assertEquals(prefix,FormulaText.preview(prefix),stream.preview(prefix));
        }
    }
    @Test public void plainTextMoneyAndCodeDoNotStartAWebView() {
        assertFalse(FormulaText.containsMath(null));
        assertFalse(FormulaText.containsMath("只有中文和 100% 的普通文本"));
        assertFalse(FormulaText.containsMath("价格 $5 到 $10，另加 \\$3"));
        assertFalse(FormulaText.containsMath("单行 `$x$` 和\n```tex\n\\[E=mc^2\\]\n```"));
        assertFalse(FormulaText.containsMath("尚未完成 $$x+y"));
    }

    @Test public void mixesInlineAndDisplayDelimitersInChinese() {
        FormulaText t = new FormulaText("设 $x$，且 \\(y\\)。\n$$x^2+y^2$$\n\\[z=\\sqrt{2}\\]");
        assertEquals(4, t.formulaCount);
        assertEquals("inline", t.parts.get(1).kind);
        assertEquals("x", t.parts.get(1).text);
        assertEquals("block", t.parts.get(5).kind);
        assertEquals("x^2+y^2", t.parts.get(5).text);
        assertFalse(t.plain().contains("$"));
        assertFalse(t.plain().contains("\\["));
    }

    @Test public void supportsNakedChemistryMultilineEquationsAndUnits() {
        FormulaText t = new FormulaText("\\ce{2H2 + O2 -> 2H2O}，\\pu{3.2 m s^{-1}}\n$$\nF=ma\n$$");
        assertEquals(3, t.formulaCount);
        assertEquals("\\ce{2H2 + O2 -> 2H2O}", t.parts.get(0).text);
        assertEquals("\\pu{3.2 m s^{-1}}", t.parts.get(2).text);
        assertTrue(t.plain().contains("2H₂ + O₂ → 2H₂O"));
        assertTrue(t.plain().contains("F=ma"));
    }

    @Test public void escapedDelimitersAndMalformattedTextStayReadable() {
        assertFalse(FormulaText.containsMath("\\$x\\$ \\ce{H2O"));
        FormulaText t = new FormulaText("\\$7；$a+\\$b$；\\[末尾");
        assertEquals(1, t.formulaCount);
        assertEquals("a+\\$b", t.parts.get(1).text);
        assertTrue(t.plain().endsWith("\\[末尾"));
    }

    @Test public void fallbackKeepsMathAndCodeLegible() {
        String s = new FormulaText("**公式** $E=mc^2$，\\(\\frac{1}{2}\\)，`$x$`").plain();
        assertEquals("公式 E=mc²，(1)/(2)，$x$", s);
    }

    @Test public void fallbackSeparatesChargesFromReactionOperators() {
        assertEquals("Ag⁺ + Cl⁻ → AgCl ↓", FormulaText.readable("\\ce{Ag+ + Cl- -> AgCl v}"));
        assertEquals("NH₄⁺ + OH⁻ → NH₃ ↑ + H₂O", FormulaText.readable("\\ce{NH4+ + OH- -> NH3 ^ + H2O}"));
        assertEquals("Ca²⁺ + CO₃²⁻ → CaCO₃ ↓", FormulaText.readable("\\ce{Ca^{2+} + CO3^{2-} -> CaCO3 v}"));
    }

    @Test public void fallbackPreservesThermalUnitsAndPhysicsSymbols() {
        assertEquals("T = 25 °C", FormulaText.readable("T = 25 ^{\\circ}\\mathrm{C}"));
        assertEquals("Eₖ=(1)/(2)mv²", FormulaText.readable("E_k=\\frac{1}{2}mv^2"));
        assertEquals("F = 3.2 N", FormulaText.readable("F = \\pu{3.2 N}"));
    }

    @Test public void previewKeepsCompletedEquationsAndHoldsUnfinishedTex() {
        String source="答案\n$$x=\\frac{17-2}{5}=3";
        assertEquals("答案\n…",FormulaText.preview(source));
        assertEquals("答案\nx=(17-2)/(5)=3",FormulaText.preview(source+"$$"));
        assertEquals("等式…",FormulaText.preview("等式$5\\times"));
        assertEquals("化学…",FormulaText.preview("化学\\ce{NaCl"));
        assertEquals("动能…",FormulaText.preview("动能\\[E_k="));
        assertEquals("价格 $25",FormulaText.preview("价格 $25"));
        assertEquals("价格 $5 到 $10",FormulaText.preview("价格 $5 到 $10"));
        assertEquals("收尾不全 $$x",new FormulaText("收尾不全 $$x").plain());
    }

    @Test public void markupIsPassedAsLiteralText() {
        String untrusted = "</script><img src=x onerror='alert(1)'>";
        FormulaText t = new FormulaText(untrusted + "$f(x)$");
        assertEquals("text", t.parts.get(0).kind);
        assertEquals(untrusted, t.parts.get(0).text);
    }
}
