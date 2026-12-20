package info.flyun.chatair.watch;

import com.google.gson.JsonObject;
import java.util.Locale;

/** Per-request preferences. "max" means the highest documented level for this model family. */
final class Reasoning {
    static final String[] LEVELS={"auto","low","high","max"};
    static final String[] LABELS={"自动","低","高","max"};
    final String level;
    final boolean show;

    Reasoning(String level, boolean show) {
        this.level = "auto".equals(level) || "low".equals(level) || "high".equals(level) ? level : "max";
        this.show = show;
    }

    String label() {
        for(int i=0;i<LEVELS.length;i++) if(LEVELS[i].equals(level))return LABELS[i];
        return "max";
    }

    static String id(String model) {
        String name=model.toLowerCase(Locale.ROOT);
        return name.startsWith("models/") ? name.substring(7) : name;
    }

    static boolean openModel(String model) {
        String m=id(model);
        return (m.startsWith("gpt-5") || m.startsWith("gpt-6") || m.startsWith("o1")
                || m.startsWith("o3") || m.startsWith("o4")) && !m.contains("chat")
                && !m.startsWith("o1-mini") && !m.startsWith("o1-preview");
    }

    static boolean deepModel(String model) {
        return model.startsWith("deepseek-v4-") || model.startsWith("deepseek-v4.") || model.equals("deepseek-flash")
                || model.equals("deepseek-pro");
    }

    static boolean supportsSummary(String model) {
        String m=id(model);
        return openModel(m) && !m.startsWith("o1") && !m.startsWith("o3-mini");
    }

    private static boolean adaptive(String m) {
        return m.startsWith("claude-opus-4-6") || m.startsWith("claude-opus-4-7")
                || m.startsWith("claude-opus-4-8") || m.startsWith("claude-opus-5")
                || m.startsWith("claude-sonnet-5") || m.startsWith("claude-haiku-5")
                || m.startsWith("claude-fable-") || m.startsWith("claude-mythos-")
                || m.startsWith("claude-sonnet-4-6");
    }

    String effort(String provider,String model) {
        if("auto".equals(level))return "";
        String m=id(model);
        boolean max="max".equals(level);
        switch(provider){
            case "gemini":
                if(max && (m.startsWith("gemini-4-neon") || m.startsWith("gemini-4-hydrogen")
                        || m.startsWith("gemini-helium")))return "XHIGH";
                if(m.startsWith("gemini-3") || m.startsWith("gemini-4-") || m.startsWith("gemini-helium"))
                    return "low".equals(level)?"LOW":"HIGH";
                if(m.startsWith("gemini-2.5-")){
                    if("low".equals(level))return "1024";
                    if(!max)return "8192";
                    return m.startsWith("gemini-2.5-pro")?"32768":"24576";
                }
                return "";
            case "claude":
                if(adaptive(m))return level;
                if(m.startsWith("claude-opus-4-5"))
                    return max?"high":level;
                return "";
            case "deepseek":
                return deepModel(m) ? level : "";
            case "openai":
                if(deepModel(m))return level;
                if(!openModel(m))return "";
                if(m.startsWith("gpt-6") || m.startsWith("gpt-5.6"))return level;
                if(m.startsWith("gpt-5-pro") || m.startsWith("o3-pro"))return "high";
                if(m.contains("-pro") && "low".equals(level))return "high";
                if(!max)return level;
                if(m.matches("gpt-5[.][2-9].*")
                        || m.startsWith("gpt-5.1-codex-max"))return "xhigh";
                return "high";
            default:return "";
        }
    }

    String note(String provider,String model) {
        if("auto".equals(level))return "强度由服务决定。";
        String value=effort(provider,model);
        if(value.isEmpty())return "此模型沿用服务默认强度。";
        if(value.equals(level))return "max".equals(level)?"最高档可能更慢、用量更多。":"强度独立于腕上简答。";
        if(Character.isDigit(value.charAt(0)))return "思考预算为 "+value+" 个词元。";
        return "此模型使用 "+value+" 档。";
    }

    int budget(String provider,String model,boolean concise) {
        int base=concise?768:2048;
        String value=effort(provider,model);
        if(!value.isEmpty() && Character.isDigit(value.charAt(0)))return Integer.parseInt(value)+base;
        if(!value.isEmpty() || id(model).equals("deepseek-reasoner"))
            return ("max".equals(level)?16384:"high".equals(level)?8192:4096)+base;
        return "openai".equals(provider) && openModel(model) ? 2*base : base;
    }

    void apply(JsonObject body,String provider,String model,boolean responses) {
        String m=id(model);
        String value=effort(provider,m);
        if("gemini".equals(provider)){
            JsonObject config=new JsonObject();
            if(!value.isEmpty()){
                if(Character.isDigit(value.charAt(0)))config.addProperty("thinkingBudget",Integer.parseInt(value));
                else config.addProperty("thinkingLevel",value);
            }
            if(show && (m.startsWith("gemini-2.5-") || m.startsWith("gemini-3") || m.startsWith("gemini-4-") || m.startsWith("gemini-helium")))
                config.addProperty("includeThoughts",true);
            if(config.size()>0)body.getAsJsonObject("generationConfig").add("thinkingConfig",config);
        } else if("claude".equals(provider)){
            if(!value.isEmpty()){
                JsonObject config=new JsonObject();
                config.addProperty("effort",value);
                body.add("output_config",config);
            }
            if((!value.isEmpty() || show) && adaptive(m)){
                JsonObject thinking=new JsonObject();
                thinking.addProperty("type","adaptive");
                if(show)thinking.addProperty("display","summarized");
                body.add("thinking",thinking);
            }
        } else if(responses){
            JsonObject reasoning=new JsonObject();
            if(!value.isEmpty())reasoning.addProperty("effort",value);
            if(show && supportsSummary(m))reasoning.addProperty("summary","auto");
            if(reasoning.size()>0)body.add("reasoning",reasoning);
        } else if(!value.isEmpty()){
            body.addProperty("reasoning_effort",value);
            if("deepseek".equals(provider)){
                JsonObject thinking=new JsonObject();
                thinking.addProperty("type","enabled");
                body.add("thinking",thinking);
            }
        }
    }
}
