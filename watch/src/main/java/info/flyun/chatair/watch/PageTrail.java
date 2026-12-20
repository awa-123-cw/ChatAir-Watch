package info.flyun.chatair.watch;

import java.util.ArrayList;

/** Breadcrumbs contain route IDs and coordinates only. Never keep an Activity or a draft here. */
final class PageTrail {
    static final String HOME = "home", CHATS = "chats", SWITCH = "switch";
    static String thread(String id) { return "thread/" + id; }

    static final class Step {
        final String page, anchor;
        final int y;
        Step(String page, String anchor, int y) {
            this.page = page;
            this.anchor = anchor;
            this.y = y;
        }
    }

    private final ArrayList<Step> parents = new ArrayList<>();

    /** Null means push or replace. A returned step describes the underlying page to uncover. */
    Step navigate(String from, String to, String anchor, int scrollY) {
        if (from == null || from.equals(to)) return null;
        boolean thread = to.startsWith("thread/");
        if (SWITCH.equals(from) && thread && to.equals(anchor)) {
            // A confirmed crown selection replaces the previous thread. Back leads to the list.
            int list = indexOf(CHATS);
            if (list >= 0) {
                Step origin = parents.get(list);
                parents.subList(list, parents.size()).clear();
                parents.add(new Step(CHATS, to, to.equals(origin.anchor) ? origin.y : -1));
            } else {
                parents.clear();
                parents.add(new Step(HOME, CHATS, 0));
                parents.add(new Step(CHATS, to, -1));
            }
            return null;
        }
        if ("answer".equals(from) && "editor".equals(to) && anchor != null) {
            int previous = indexOf(to);
            if (previous >= 0) parents.subList(previous, parents.size()).clear();
        }
        // Sending another question creates a fresh answer, not the old reading position.
        if ("editor".equals(from) && "answer".equals(to) && anchor != null) {
            int prior = indexOf(to);
            if (prior >= 0) parents.subList(prior, parents.size()).clear();
        }
        int match = indexOf(to);
        if (match >= 0) {
            Step result = parents.get(match);
            parents.subList(match, parents.size()).clear();
            return result;
        }
        if (HOME.equals(to) || (CHATS.equals(to) && from.startsWith("thread/"))) {
            parents.clear();
            if (CHATS.equals(to)) parents.add(new Step(HOME, CHATS, 0));
            return new Step(to, from, -1);
        }
        // Bound memory even during a long chain of follow-up questions.
        if (parents.size() == 16) parents.remove(1);
        parents.add(new Step(from, anchor, scrollY));
        return null;
    }

    private int indexOf(String page) {
        for (int i = parents.size() - 1; i >= 0; i--)
            if (parents.get(i).page.equals(page)) return i;
        return -1;
    }
}
