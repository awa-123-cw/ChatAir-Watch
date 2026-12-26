package info.flyun.chatair.watch;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import static info.flyun.chatair.watch.WatchStore.Turn;

/** All destructive operations here use a dedicated temporary database. */
final class ChatHistoryTest {
    static void run(Context context, Bundle results) throws Exception {
        String file = "qa-sessions-" + UUID.randomUUID();
        SharedPreferences prefs = context.getSharedPreferences("qa-sessions", Context.MODE_PRIVATE);
        String old = new JSONArray().put(legacy("a", 2)).put(legacy("b", 1)).put(legacy("a", 1)).toString();
        prefs.edit().putString("recent", old).apply();
        try {
            // Start from a real version-one table, including a message sent before speaker labels existed.
            try(android.database.sqlite.SQLiteDatabase oldDb=context.openOrCreateDatabase(file,Context.MODE_PRIVATE,null)){
                oldDb.execSQL("CREATE TABLE chats(thread TEXT PRIMARY KEY NOT NULL,title TEXT NOT NULL,mode TEXT NOT NULL,pinned INTEGER NOT NULL DEFAULT 0,last_id INTEGER NOT NULL DEFAULT 0,turns INTEGER NOT NULL DEFAULT 0,partial INTEGER NOT NULL DEFAULT 0)");
                oldDb.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT,thread TEXT NOT NULL REFERENCES chats(thread) ON DELETE CASCADE,mode TEXT NOT NULL,question TEXT NOT NULL,body TEXT NOT NULL,partial INTEGER NOT NULL)");
                oldDb.execSQL("CREATE TABLE migrations(name TEXT PRIMARY KEY)");
                oldDb.execSQL("INSERT INTO chats(thread,title,mode,pinned,turns,last_id) VALUES('old','原会话','数学',1,1,1)");
                oldDb.execSQL("INSERT INTO messages(thread,mode,question,body,partial) VALUES('old','数学','问题','回答',0)");
                oldDb.setVersion(1);
            }
            try (ChatHistory h = new ChatHistory(context, prefs, file)) {
                check(h.chat("old").pinned && "ChatAir".equals(h.messages("old",0,1).get(0).speaker),"version 1 migration");
                h.delete("old");
                results.putBoolean("v1to2",true);
                check(h.count()==2 && h.chat("a").turns==2 && h.chat("b").turns==1,"legacy grouping");
                check(!prefs.contains("recent"),"migration prefs");
                check(h.chat("a").partial && !h.chat("b").partial,"partial markers");
                check(h.context("a").equals(Arrays.asList("Q1","A1","Q2","A2")),"migration order");
                h.rename("a","  旧会话  ");
                h.pin("a",true);
                results.putBoolean("migrated",true);
            }
            // Recreate a crash after database commit but before preferences hit disk.
            prefs.edit().putString("recent",old).apply();
            try (ChatHistory h = new ChatHistory(context, prefs, file)) {
                check(h.chat("a").turns==2 && h.count()==2,"migration replay");
                for(int i=3;i<=23;i++){
                    Turn t = new Turn("数学","Q"+i,"a");
                    t.body="A"+i;
                    h.save(t);
                    h.save(t);
                }
                Turn other=new Turn("物理","Q24","b");
                other.body="B24";
                h.save(other);
                check(h.indexOf("a")==0 && h.chat("a").pinned && "旧会话".equals(h.chat("a").title),
                        "title and pin persist on follow-up");
                int n=23;
                for(int off=0;off<23;off+=ChatHistory.CHAT_PAGE){
                    List<Turn> page=h.messages("a",off,ChatHistory.CHAT_PAGE);
                    for(int i=page.size()-1;i>=0;i--){
                        Turn t=page.get(i);
                        check(t.question.equals("Q"+n) && t.body.equals("A"+n),"history page at "+n);
                        n--;
                    }
                }
                check(n==0 && h.chat("a").turns==23,"history length");
                check(h.context("a").size()==12 && h.context("a").get(0).equals("Q18")
                        && h.context("a").get(11).equals("A23") && !h.context("a").contains("B24"),"context bound");
                check(h.context("b").equals(Arrays.asList("Q1","A1","Q24","B24")),"isolated context");
                h.pin("a",false);
                check(h.indexOf("b")==0 && h.indexOf("a")==1,"unpin order");
                for(int i=0;i<25;i++){
                    Turn turn = new Turn("翻译","重复标题","t"+i);
                    turn.body="ok";
                    h.save(turn);
                }
                check(h.count()==27 && h.list(12,12).size()==12 && h.list(24,12).size()==3,"list page");
                check(h.indexOf("a")==26,"index after multiple pages");
                h.delete("a");
                check(h.messages("a",0,40).isEmpty() && h.chat("a")==null && h.context("b").size()==4,
                        "delete only one conversation");
                h.delete("t1");
                check(h.chat("t2")!=null && h.chat("t1")==null,"same title independent");
                results.putInt("roundsChecked",23);
                results.putInt("chatsChecked",27);
                results.putBoolean("boundedContext",true);
                results.putBoolean("deleteIsolated",true);
            }
            try(ChatHistory h=new ChatHistory(context,prefs,file)){
                check(h.count()==25 && h.chat("a")==null,"delete persisted");
                h.clear();
                check(h.count()==0 && h.context("b").isEmpty(),"clear cascade");
            }
            sessionOptions(context, results);
            results.putString("stream","\nPASS conversation database "+results);
        } finally {
            prefs.edit().clear().apply();
            context.deleteDatabase(file);
        }
    }

    /** Version migrations, per-thread model overrides and reversible context boundaries. */
    static void sessionOptions(Context context, Bundle results) throws Exception {
        String file = "qa-options-" + UUID.randomUUID();
        SharedPreferences prefs = context.getSharedPreferences("qa-options", Context.MODE_PRIVATE);
        prefs.edit().clear().apply();
        try {
            try (android.database.sqlite.SQLiteDatabase oldDb =
                         context.openOrCreateDatabase(file, Context.MODE_PRIVATE, null)) {
                oldDb.execSQL("CREATE TABLE chats(thread TEXT PRIMARY KEY NOT NULL,title TEXT NOT NULL,mode TEXT NOT NULL,pinned INTEGER NOT NULL DEFAULT 0,last_id INTEGER NOT NULL DEFAULT 0,turns INTEGER NOT NULL DEFAULT 0,partial INTEGER NOT NULL DEFAULT 0)");
                oldDb.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT,thread TEXT NOT NULL REFERENCES chats(thread) ON DELETE CASCADE,mode TEXT NOT NULL,question TEXT NOT NULL,body TEXT NOT NULL,partial INTEGER NOT NULL,speaker TEXT NOT NULL DEFAULT 'ChatAir')");
                oldDb.execSQL("CREATE TABLE migrations(name TEXT PRIMARY KEY)");
                oldDb.execSQL("INSERT INTO chats(thread,title,mode,pinned,last_id,turns,partial) VALUES('a','旧会话','数学',0,2,2,0)");
                oldDb.execSQL("INSERT INTO messages(id,thread,mode,question,body,partial) VALUES(1,'a','数学','Q1','A1',0)");
                oldDb.execSQL("INSERT INTO messages(id,thread,mode,question,body,partial) VALUES(2,'a','数学','Q2','A2',0)");
                oldDb.setVersion(2);
            }
            ThreadModel deep = ThreadModel.of("deepseek", "deepseek-v4.1-flash");
            try (ChatHistory h = new ChatHistory(context, prefs, file)) {
                ChatHistory.Chat migrated = h.chat("a");
                check(migrated != null && migrated.modelProvider.isEmpty() && migrated.modelName.isEmpty()
                        && migrated.contextStart == 0 && migrated.contextUndo == -1,
                        "version 2 to 4 defaults");
                check(h.messages("a", 0, 10).size() == 2, "version 2 history preserved");
                check(h.context("a", 6).equals(Arrays.asList("Q1","A1","Q2","A2")), "version 2 context preserved");

                h.setModel("a", deep);
                Turn other = new Turn("物理", "Qb", "b");
                other.body = "Ab";
                h.save(other);
                check("deepseek".equals(h.chat("a").modelProvider)
                        && "deepseek-v4.1-flash".equals(h.chat("a").modelName), "thread model saved");
                check(h.chat("b").modelProvider.isEmpty() && h.chat("b").modelName.isEmpty(),
                        "new thread inherited global model");
                h.setModel("b", ThreadModel.of("claude", "claude-haiku-5-5"));
                check("deepseek".equals(h.chat("a").modelProvider)
                        && "claude".equals(h.chat("b").modelProvider), "thread models isolated");
                h.setModel("b", ThreadModel.GLOBAL);
                check("deepseek".equals(h.chat("a").modelProvider)
                        && h.chat("b").modelProvider.isEmpty(), "clearing one thread preserved another");

                long boundary = h.resetContext("a");
                check(boundary == 2 && h.chat("a").contextStart == 2, "reset boundary recorded");
                check(h.chat("a").turns == 2, "reset kept turn count");
                check(h.messages("a", 0, 10).size() == 2, "history still visible after reset");
                check(h.context("a", 6).isEmpty(), "reset context empty");
                check(h.context("b", 6).equals(Arrays.asList("Qb","Ab")), "reset isolated to current thread");
                check(h.chat("a").contextUndo == 0, "reset records previous context boundary");
                check(h.undoResetContext("a") == 0, "undo restores previous context boundary");
                check(h.chat("a").contextUndo == -1, "undo action is consumed");
                check(h.context("a", 6).equals(Arrays.asList("Q1","A1","Q2","A2")),
                        "undo restores prior history");
                check(h.undoResetContext("a") == -1, "undo without a reset is a no-op");
                h.resetContext("a");
                h.save(new Turn("数学", "没有正文", "a"));
                check(h.chat("a").contextUndo == 0, "empty reply retained the undo action");
                Turn retry = h.messages("a", 0, 1).get(0);
                retry.body = "A2 retry";
                retry.thought = "summary only";
                retry.thoughtExpanded = true;
                h.replace(retry);
                Turn stored = h.messages("a", 0, 1).get(0);
                check(stored.id == retry.id && stored.body.equals(retry.body) && h.chat("a").turns == 2,
                        "retry replaced the existing answer");
                check(stored.thought.isEmpty() && !stored.thoughtExpanded, "retry summary stayed transient");
                check(h.chat("a").contextUndo == 0 && h.context("a", 6).isEmpty(),
                        "replacing an old answer did not add a new context turn");

                Turn q3 = new Turn("数学", "Q3", "a");
                q3.body = "A3";
                h.save(q3);
                check(h.chat("a").contextStart == boundary && h.chat("a").contextUndo == -1
                        && h.undoResetContext("a") == -1, "new turn consumed only the undo action");
                check(h.context("a", 6).equals(Arrays.asList("Q3","A3")), "post-reset context only new turn");
                Turn q4 = new Turn("数学", "Q4", "a");
                q4.body = "A4";
                h.save(q4);
                check(h.messages("a", 0, 10).size() == 4, "full history retained");
                check(h.context("a", 6).equals(Arrays.asList("Q3","A3","Q4","A4")), "post-reset context grows");
                Turn fresh = new Turn("翻译", "Qc", "c");
                fresh.body = "Ac";
                h.save(fresh);
                check(h.chat("c").contextStart == 0
                        && h.context("c", 6).equals(Arrays.asList("Qc","Ac")), "new conversation empty boundary");

                h.resetContext("a");
                check(h.context("a", 6).isEmpty(), "second reset applies again");
                check(h.undoResetContext("a") == 2, "second reset undo returns to its previous boundary");
                check(h.context("a", 6).equals(Arrays.asList("Q3","A3","Q4","A4")),
                        "second reset undo keeps post-first-reset conversation");
                h.resetContext("a");
            }
            try (ChatHistory h = new ChatHistory(context, prefs, file)) {
                check(h.chat("a").contextUndo == 2 && h.context("a").isEmpty(),
                        "unused undo persisted after restart");
                Turn q5 = new Turn("数学", "Q5", "a");
                q5.body = "A5";
                h.save(q5);
            }
            try (ChatHistory h = new ChatHistory(context, prefs, file)) {
                check("deepseek".equals(h.chat("a").modelProvider)
                        && "deepseek-v4.1-flash".equals(h.chat("a").modelName), "model persisted after restart");
                check(h.chat("a").contextStart > 0 && h.chat("a").contextUndo == -1,
                        "restart retained the boundary without reviving a consumed undo");
                check(h.messages("a", 0, 20).size() == 5, "restart kept all messages");
                check(h.context("a", 6).equals(Arrays.asList("Q5","A5")), "restart context respects boundary");
                check(h.context("b", 6).equals(Arrays.asList("Qb","Ab")), "restart reset isolation");
                check(h.chat("b").modelProvider.isEmpty(), "restart global fallback");
            }
            results.putBoolean("sessionMigration", true);
            results.putBoolean("threadModelIsolation", true);
            results.putBoolean("contextReset", true);
            results.putBoolean("contextResetPersisted", true);
            results.putBoolean("contextUndoExpiresOnInsert", true);
            results.putBoolean("retrySummaryTransient", true);
        } finally {
            prefs.edit().clear().apply();
            context.deleteDatabase(file);
        }
    }
    private static JSONObject legacy(String id,int n) throws Exception {
        return new JSONObject().put("thread",id).put("mode","数学").put("q","Q"+n)
                .put("a","A"+n).put("partial",n==2);
    }
    private static void check(boolean value,String text){
        if(!value)throw new AssertionError(text);
    }
}
