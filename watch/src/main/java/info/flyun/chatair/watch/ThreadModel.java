package info.flyun.chatair.watch;

import java.util.Arrays;

/** Per-thread model override. Empty provider/model inherits the global chat settings. */
final class ThreadModel {
    static final ThreadModel GLOBAL = new ThreadModel("", "");
    final String provider, model;

    private ThreadModel(String provider, String model) {
        this.provider = provider;
        this.model = model;
    }

    static ThreadModel of(String provider, String model) {
        if (provider == null || model == null) return GLOBAL;
        provider = provider.trim();
        model = model.trim();
        if (provider.isEmpty() || model.isEmpty() || model.length() > 256
                || model.indexOf('\n') >= 0 || model.indexOf('\r') >= 0
                || !Arrays.asList(WatchStore.PROVIDERS).contains(provider)) {
            return GLOBAL;
        }
        return new ThreadModel(provider, model);
    }

    boolean inherited() {
        return provider.isEmpty();
    }

    String provider(String fallback) {
        return inherited() ? fallback : provider;
    }

    String model(String globalProvider, String globalModel) {
        return inherited() ? globalModel : model;
    }

    boolean matches(String storedProvider, String storedModel) {
        if (inherited()) return storedProvider == null || storedProvider.trim().isEmpty();
        return provider.equals(storedProvider) && model.equals(storedModel);
    }

    String label(String globalProvider, String globalModel) {
        if (inherited()) return "全局 · " + shortModel(globalModel);
        return providerName(provider) + " · " + shortModel(model);
    }

    static String providerName(String provider) {
        switch (provider == null ? "" : provider) {
            case "openai": return "OpenAI";
            case "deepseek": return "DeepSeek";
            case "gemini": return "Gemini";
            case "claude": return "Claude";
            default: return provider == null ? "" : provider;
        }
    }

    static String shortModel(String model) {
        if (model == null) return "";
        String value = model.trim();
        if (value.startsWith("models/")) value = value.substring(7);
        return value.length() <= 24 ? value : value.substring(0, 23) + "…";
    }

    /** Compact tag for the conversation list, where space is limited next to the title. */
    static String tagModel(String model) {
        if (model == null) return "";
        String value = model.trim();
        if (value.startsWith("models/")) value = value.substring(7);
        return value.length() <= 15 ? value : value.substring(0, 14) + "…";
    }

    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ThreadModel)) return false;
        ThreadModel that = (ThreadModel) other;
        return provider.equals(that.provider) && model.equals(that.model);
    }

    @Override public int hashCode() {
        return 31 * provider.hashCode() + model.hashCode();
    }
}
