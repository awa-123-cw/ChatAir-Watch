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
            results.putString("stream","\nPASS conversation database "+results);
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
