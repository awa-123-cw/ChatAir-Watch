package info.flyun.chatair.watch;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import android.view.View;
import android.view.ViewGroup;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * On a new emulator install with the loopback SSE fixture forwarded, run CrownDeviceTest
 * with -e flow yes. Force-stop the target, then use -e flow history for a cold read.
 * Both leave the test configuration and history in place.
 * Use -e flow editor for offline draft and simulated dictation checks.
 */
final class WatchFlowTest {
    private static final String URL = "http://127.0.0.1:18871/";
    private static final String QUESTION = "求解方程 5x+2=17，请用公式表示。";
    private final Instrumentation runner;
    private final Bundle results;
    private MainActivity activity;

    WatchFlowTest(Instrumentation runner, Bundle results) {
        this.runner = runner;
        this.results = results;
    }

    void run(String flow) throws Exception {
        try {
            if("callScene".equals(flow)){
                check(android.os.Build.MODEL.contains("sdk_")||android.os.Build.FINGERPRINT.contains("generic"),"emulator only");
                launch();
                results.putString("stream",new CallSceneTest(runner,activity).run());return;
            }
            launch();
            if("callDesign".equals(flow)){callDesignFlow();return;}
            if("contextPin".equals(flow)){contextPinFlow();return;}
            if("orbQA".equals(flow)){results.putString("stream",new OrbConnectionTest(runner,activity).run());return;}
            if("emberQA".equals(flow) || "emberFrames".equals(flow)){
                results.putString("stream",new EmberFrames(runner,activity).run("emberFrames".equals(flow)));return;
            }
            if("corners".equals(flow)){ cornerFlow();return; }
            if("lens".equals(flow)){ lensFlow();return; }
            if("orbitFrames".equals(flow)){
                settled("home");OrbitFrames.capture(runner,activity);
                results.putString("stream","\nPASS 3 orbit frame sequences");return;
            }
            if("looks".equals(flow)){
                settled("home");OrbitFrames.looks(runner,activity);
                results.putString("stream","\nPASS four independent moving orb designs");return;
            }
            if("burst".equals(flow)){burstFlow();return;}
            if("callLive".equals(flow)||"voiceSync".equals(flow)||"voices".equals(flow)||"gallery".equals(flow)||"captions".equals(flow)||"features".equals(flow)||"live".equals(flow)||"liveDemo".equals(flow)||"loudness".equals(flow)||"volume".equals(flow)||"barge".equals(flow)){
                featureChecks(flow);return;
            }
            if ("wave".equals(flow)) {
                waveFlow();
                return;
            }
            if ("reasoning".equals(flow)){
                reasoningFlow();
                return;
            }
            if ("demo".equals(flow)) {
                examples();
                if(results.getString("stream","").contains("PASS")){
                    activity.db.configure("deepseek", URL, "deepseek-flash", "mock-only", false);
                    check(activity.db.prefs.edit().commit(),"flush emulator fixture settings");
                }
                return;
            }
            if ("motion".equals(flow)) {
                motionFlow();
                return;
            }
            if ("editor".equals(flow)) {
                checkEditorFlow();
                return;
            }
            if ("sessions".equals(flow)) {
                sessionFlow();
                return;
            }
            if ("sessionModel".equals(flow)) {
                sessionModelFlow();
                return;
            }
            if ("examples".equals(flow)) {
                examples();
                return;
            }
            boolean historyOnly = "history".equals(flow);
            WatchStore db = activity.db;
            if (!historyOnly) {
                if (!db.prefs.getAll().isEmpty() || db.chats.count()!=0) {
                    results.putString("stream", "\nSKIP existing preferences or history; data unchanged");
                    return;
                }
                db.configure("openai", URL, "watch-local-test", "mock-only", false);
                checkConfig(db);
                sendQuestion();
                verifyFormula("answer");
                close();
                launch();
            }
            checkConfig(activity.db);
            WatchStore.Turn saved = savedTurn();
            click("会话");
            click(ChatNavigation.title(saved.question));
            verifyFormula("history");
            if (!historyOnly) {
                click("管理会话");click("新问题");
                checkEditor("输入问题", "在这里打字…", "");
                results.putBoolean("newQuestionBlank", true);
            }
            results.putString("stream", "\nPASS " + (historyOnly ? "history read" : "flow and relaunch")
                    + " " + results);
        } finally {
            if (activity != null) runner.runOnMainSync(activity::finish);
        }
    }

    private void featureChecks(String flow)throws Exception{
        WatchStore db=activity.db;
        if(!"live".equals(flow))
            check(android.os.Build.MODEL.contains("sdk_")||android.os.Build.FINGERPRINT.contains("generic"),"emulator only");
        check(db.prefs.getAll().isEmpty()&&db.chats.count()==0,"requires empty fixture profile");
        db.configure("openai",URL,"watch-local-test","mock-only",false);
        db.configure("live","http://127.0.0.1:18872/v1","moss-live-1.1","mock-only",false);
        db.configure("asr",URL+"v1","DeepSeek ASR","mock-only",false);
        db.configure("image",URL+"v1",WatchApi.defaultModel("image"),"mock-only",false);
        check("openai".equals(db.provider()),"auxiliary config changed chat model");
        if("liveDemo".equals(flow)){
            examplesForRecording(db);
            results.putString("stream","\nPASS offline demo ready");return;
        }
        settled("home");
        if("gallery".equals(flow)){galleryFlow();return;}
        if("captions".equals(flow)){captionFlow();return;}
        if("voiceSync".equals(flow)){
            db.configure("live","http://127.0.0.1:18872/partial/v1","moss-live-1.1","mock-only",false);
            click("设置");click("语音与生图");click("通话音色 服务默认");
            waitTitle("第一页");waitTitle("部分同步 · 1 个");
            click("刷新账号音色");waitTitle("部分同步 · 1 个");
            click("选择音色 第一页");waitTitle("第一页");
            click("通话音色 第一页");click("添加音色 ID");
            ui(()->{
                EditText id=editor();id.setText("  54fe6413-c0ac-4ea8-91e8-0f95706e04b6  ");
                ((EditText)find(activity.root,v->v instanceof EditText && v!=id)).setText("测试自选");
                return null;
            });
            click("保存并选用");waitTitle("测试自选");
            check("54fe6413-c0ac-4ea8-91e8-0f95706e04b6".equals(db.voiceId()),"manual id not trimmed");
            close();launch();settled("home");
            click("设置");click("语音与生图");click("通话音色 测试自选");waitTitle("测试自选");
            click("选择音色 第一页");click("通话音色 第一页");waitTitle("测试自选");
            click("返回");db.configure("live","http://127.0.0.1:18872/v1","moss-live-1.1","mock-only",false);
            check(db.voiceId().isEmpty(),"voice selection leaked across services");
            close();launch();settled("home");click("设置");click("语音与生图");click("通话音色 服务默认");
            waitTitle("账号 16 个");
            check(ui(()->!hasText("测试自选")&&!hasText("第一页")),"old account names leaked");
            ui(()->{editor().setText("distant-2");return null;});
            click("选择音色 远海");check("distant-2".equals(db.voiceId()),"id search failed");
            click("通话音色 远海");click("刷新账号音色");waitTitle("账号 16 个");
            ui(()->{editor().setText("海港");return null;});
            click("选择音色 海港");check("mock-harbor".equals(db.voiceId()),"name search failed");
            db.configure("live","http://127.0.0.1:18872/empty/v1","moss-live-1.1","mock-only",false);
            close();launch();settled("home");click("设置");click("语音与生图");click("通话音色 服务默认");
            waitTitle("账号 0 个");check(ui(()->!hasText("海港")),"empty account retained earlier results");
            click("添加音色 ID");
            ui(()->{editor().setText("manual-example");return null;});
            click("保存并选用");waitTitle("音色 · xample");
            click("通话音色 音色 · xample");click("移除 音色 · xample");click("确认移除");
            waitTitle("账号 0 个");check(db.voiceId().isEmpty() && db.localVoices().isEmpty(),"removed ID still selected");
            db.configure("live","http://127.0.0.1:18872/v1","moss-live-1.1","incorrect-test-key",false);
            close();launch();settled("home");click("设置");click("语音与生图");click("通话音色 服务默认");
            waitTitle("同步失败");check(ui(()->!hasText("账号 0 个")),"auth failure shown as no voices");
            results.putString("stream","\nPASS partial results, retry, manual ID, persistence, account separation, search, empty list, removal and auth failure");return;
        }
        if("voices".equals(flow)){
            click("设置");click("语音与生图");click("通话音色 服务默认");
            waitTitle("账号 16 个");
            check(ui(()->hasText("海港") && !hasText("暖暖")),"account results mixed into presets");
            click("更多音色");waitTitle("远海");
            click("选择音色 海港");waitTitle("海港");
            click("通话音色 海港");click("预设音色");click("选择音色 爱弥斯");
            check("40367e53-0491-4127-b2e2-4ec84fbbe247".equals(db.voiceId()),"opening voice id");
            close();launch();settled("home");
            click("实时通话");waitTitle("正在聆听");
            check("爱弥斯".equals(db.voiceName()),"saved voice rejected on open");
            String[][] choices={
                {"解说视频","421796db-7126-4f87-86b0-10e6c6d3ea9d"},
                {"宣传片音色","808fcfd1-0e81-48b9-9d89-39382f582271"},
                {"正气女警官","8d85572c-a662-4d4b-b73f-9c5e7332bfc0"},
                {"冷静古风御姐","b3adf22d-e173-4b3c-a2e4-d11e5e6699c9"}
            };
            for(String[] option:choices){
                click("切换音色");click("预设音色");click("选择音色 "+option[0]);
                await("confirmed "+option[0],4000,()->option[1].equals(db.voiceId()) && option[0].equals(db.voiceName()));
            }
            click("切换音色");click("选择音色 不可用样本");waitTitle("助手  已拒绝换声");
            check("冷静古风御姐".equals(db.voiceName()) && choices[3][1].equals(db.voiceId()),"rejected change persisted");
            click("切换音色");click("预设音色");click("选择音色 暖暖");
            await("voice acknowledgement",4000,()->"暖暖".equals(db.prefs.getString("live.voice.name","")));
            click("挂断");await("hangup",4000,()->activity.art.moving());
            click("设置");click("语音与生图");click("通话音色 暖暖");click("预设音色");click("选择音色 服务默认");
            check(db.prefs.getString("live.voice.id","").isEmpty(),"default id persisted");
            results.putString("stream","\nPASS account deduplication, five voice IDs, relaunch, rejected switch, recovery and reset");return;
        }
        if("loudness".equals(flow)){
            db.voice("mock-level","音量回环");
            click("实时通话");waitTitle("正在回答");click("通话音量");
            LiveOrb orb=ui(()->(LiveOrb)find(activity.root,v->v instanceof LiveOrb));
            MossLive call=ui(()->orb.audio);
            if(android.media.audiofx.AcousticEchoCanceler.isAvailable()){
                await("built-in speaker and default gain at playback head",2500,
                        ()->call.canBoost() && call.level>.23f && call.level<.32f);
                results.putFloat("start",call.level);
                click("提高助手音量");
                await("first audible increase",1500,()->call.level>.43f && call.level<.53f);
                results.putFloat("oneStep",call.level);
                turn(1);
                await("second audible increase",1500,()->call.level>.74f && call.level<.90f);
                results.putFloat("twoSteps",call.level);
            }else{
                // The stock emulator has no echo canceller. Changing the requested
                // gain must not drive the orb above the actual unboosted waveform.
                results.putString("route","no AEC, unity cap");
                for(int step=8;step<=10;step++){
                    if(step==9)click("提高助手音量");
                    if(step==10)turn(1);
                    int requested=LiveGain.percent(step,true);
                    await("speaker setting "+step,1800,()->call.speakerControls() && call.gain==requested);
                    SystemClock.sleep(250);
                    float actual=call.visualLevel(call.visual(),SystemClock.uptimeMillis());
                    check(!call.canBoost() && actual>.05f && actual<.09f,"unexpected protected level "+actual);
                    results.putFloat("step"+step,actual);
                }
            }
            int stream=android.media.AudioManager.STREAM_MUSIC;
            android.media.AudioManager service=activity.getSystemService(android.media.AudioManager.class);
            int original=service.getStreamVolume(stream);
            // Simulate losing the speaker authorization independently of the physical track.
            call.speaker=false;
            await("external or unknown output actually back at unity",1500,()->call.level>.05f && call.level<.09f);
            results.putFloat("noSpeaker",call.level);
            await("panel reflects route",1200,()->{
                android.widget.SeekBar slider=(android.widget.SeekBar)find(activity.root,
                        v->"助手音量".equals(v.getContentDescription()));
                return slider!=null && slider.getMax()==6 && slider.getProgress()==6;
            });
            for(int i=0;i<6;i++)click("降低助手音量");
            await("silence",1200,()->call.level==0);
            check(original==service.getStreamVolume(stream),"app gain changed system media stream");
            check(activity.db.prefs.getInt("live.speakerGain",0)>=1000,"external volume erased speaker setting");
            click("挂断");await("return",3200,()->activity.art.moving());
            results.putString("stream","\nPASS output meter, independent gain, route protection, mute "+results);return;
        }
        if("volume".equals(flow)){
            int original=activity.getVolumeControlStream();
            android.media.AudioManager audio=activity.getSystemService(android.media.AudioManager.class);
            int stream=android.media.AudioManager.STREAM_MUSIC;
            int mode=audio.getMode();
            click("实时通话");waitTitle("正在聆听");
            check(activity.getVolumeControlStream()==stream,"hardware volume keys not bound to media");
            int level=audio.getStreamVolume(stream);
            click("通话音量");
            await("mini orb above panel",900,()->{
                View orb=find(activity.root,v->v instanceof LiveOrb);
                View panel=find(activity.root,v->v instanceof CallVolume);
                return orb!=null && orb.getScaleX()<.43f && panel!=null
                        && panel.getTop()>activity.px(228) && panel.getBottom()<activity.px(390);
            });
            View slider=ui(()->find(activity.root,v->"助手音量".equals(v.getContentDescription())));
            check(slider!=null,"missing app volume slider");
            await("media control visible alongside assistant",1600,()->{
                View other=find(activity.root,v->"系统音量".equals(v.getContentDescription()));
                return other instanceof android.widget.SeekBar && other!=slider && other.isShown() &&
                    ((android.widget.SeekBar)other).getProgress()==level;
            });
            android.widget.SeekBar bar=(android.widget.SeekBar)slider;
            int initial=ui(bar::getProgress);
            turn(-1);
            await("crown acts on assistant slider",1800,()->bar.getProgress()==initial-1);
            check(audio.getStreamVolume(stream)==level,"assistant control changed system volume");
            click("提高助手音量");
            await("button updates same slider",1800,()->bar.getProgress()==initial);
            click("调节系统音量");
            int direction=level<audio.getStreamMaxVolume(stream)?1:-1;
            turn(direction);
            await("explicit system adjustment",2000,()->audio.getStreamVolume(stream)==level+direction);
            click(direction>0?"降低系统音量":"提高系统音量");
            await("system restore",2000,()->audio.getStreamVolume(stream)==level);
            click("调节助手音量");
            check(ui(bar::getProgress)==initial,"system adjustment changed assistant");
            long touch=SystemClock.uptimeMillis();
            finger(slider,touch,MotionEvent.ACTION_DOWN,.35f,.5f);
            finger(slider,touch,MotionEvent.ACTION_MOVE,.25f,.5f);
            finger(slider,touch,MotionEvent.ACTION_UP,.25f,.5f);
            await("gain adjustment",2000,()->activity.db.prefs.getInt("live.speakerGain",100)<90);
            click("通话音量");
            await("dismiss volume",700,()->find(activity.root,v->"助手音量".equals(v.getContentDescription()))==null
                   && find(activity.root,v->v instanceof LiveOrb).getScaleX()==1);
            click("通话音量");click("挂断");
            await("return",3600,()->activity.art.moving()&&audio.getMode()==mode);
            check(activity.getVolumeControlStream()==original,"call stream binding leaked");
            click("实时通话");waitTitle("正在聆听");click("通话音量");
            await("saved assistant level",2000,()->{
                View v=find(activity.root,w->"助手音量".equals(w.getContentDescription()));
                return v instanceof android.widget.SeekBar && ((android.widget.SeekBar)v).getProgress()<initial;
            });
            await("automatic return to subtitles",4450,()->find(activity.root,v->v instanceof CallVolume)==null);
            click("挂断");await("return",3200,()->activity.art.moving());
            db.prefs.edit().remove("live.speakerGain").putInt("live.gain",500).apply();
            click("设置");click("语音与生图");click("播放声道 媒体");click("通话声道");
            close();launch();settled("home");click("实时通话");waitTitle("正在聆听");
            check(activity.getVolumeControlStream()==android.media.AudioManager.STREAM_VOICE_CALL,"compatibility stream");
            LiveOrb oldOrb=ui(()->(LiveOrb)find(activity.root,v->v instanceof LiveOrb));
            check(ui(()->oldOrb.audio.gain>=1000),"previous maximum lost on upgrade");
            click("挂断");await("restore after compatibility mode",4000,()->activity.art.moving()&&audio.getMode()==mode);
            results.putString("stream","\nPASS media and communication streams, crown, buttons, slider, persistence, audio restoration");return;
        }
        if("barge".equals(flow)){
            db.voice("mock-barge","回环");
            click("实时通话");waitTitle("正在回答");waitTitle("你在说话");waitTitle("正在思考");
            SystemClock.sleep(460);
            check(ui(()->hasText("正在思考")),"stale playback callback erased thinking state");
            waitTitle("正在回答");waitTitle("正在聆听");
            check(ui(()->hasText("助手  接着说。")&&!hasText("助手  迟到的旧字幕")),"late transcript leaked");
            click("挂断");await("return",3200,()->activity.art.moving());
            results.putString("stream","\nPASS barge-in, late stop, second turn, subtitle isolation");return;
        }
        if("callLive".equals(flow)){
            // Remove the test harness's own wake request so only the call can hold the display.
            runner.runOnMainSync(()->activity.getWindow().clearFlags(
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            for(int id:new int[]{ThemePalette.ULTRAVIOLET,ThemePalette.EMBER}){
                runner.runOnMainSync(()->{activity.applyTheme(ThemePalette.get(id));activity.home();});
                settled("home");
                liveFlow();
            }
            callScreenFlow(db);
            results.putString("stream","\nPASS both illustrated calls: captions, mute, interrupt, hangup, screen on in eco, retry and shutdown");return;
        }
        if("live".equals(flow)){
            liveFlow();
            results.putString("stream","\nPASS duplex PCM, mute, unmute, interrupt, close and wave resume");return;
        }
        click("设置");click("服务与模型 openai");click(WatchStore.TITLES[0]+" 当前");
        // Simulate double tapping while automatic discovery is already in flight.
        ui(()->{
            View detect=find(activity.root,v->"检测可用模型".equals(v.getContentDescription()));
            check(detect!=null && detect.performClick() && detect.performClick(),"discovery tap");
            return null;
        });
        click("选择 mock-story");click("保存并启用");settled("home");
        check("mock-story".equals(db.model("openai")),"picked model");
        click("设置");click("服务与模型 openai");click(WatchStore.TITLES[0]+" 当前");
        check(db.hasKey("openai"),"key not retained on model switch");
        click("选择 watch-local-test");click("保存并启用");settled("home");
        check("watch-local-test".equals(db.model("openai")),"automatic detection");
        click("打字提问");click("角色与提示词");click("新建提示词");
        ui(()->{
            EditText name=editor();name.setText("守灯人");
            ((EditText)find(activity.root,v->v instanceof EditText && v!=name)).setText("你是灯塔的守灯人，请用对白推进故事。");
            return null;
        });
        click("保存并使用");waitTitle("守灯人");
        click("角色与提示词");click("编辑 守灯人");click("保存并使用");waitTitle("守灯人");
        ui(()->{editor().setText("你好");editor().setSelection(1);return null;});
        click("听写");SystemClock.sleep(850);click("完成");
        await("DeepSeek WAV insertion",9000,()->!activity.voice.busy() && "你海上有雾好".contentEquals(editor().getText()));
        click("听写");click("取消听写");
        check(ui(()->"你海上有雾好".contentEquals(editor().getText())),"cancelled dictation edited text");
        ui(()->{editor().setText("雾里有什么？");return null;});
        final View root=activity.root;
        click("发送");waitTitle("我把灯调亮了一格。\n「听，雾里有船钟。」");
        SystemClock.sleep(400);
        ui(()->{editor().setText("然后呢");editor().requestFocus();return null;});
        check(ui(()->root==activity.root && hasText("雾里有什么？")),"history not mounted with editor");
        click("发送");waitTitle("「顺着光走。」我推开了通往塔顶的木门。");
        SystemClock.sleep(400);
        check(ui(()->root==activity.root && hasText("雾里有什么？")),"previous turn lost");
        ChatHistory.IO.submit(()->{}).get(5,TimeUnit.SECONDS);
        check(db.chats.count()==1 && db.chats.list(0,1).get(0).turns==2,"same conversation");
        for(WatchStore.Turn turn:db.chats.messages(db.chats.list(0,1).get(0).thread,0,2))
            check("守灯人".equals(turn.speaker),"saved turn lost its role");
        close();launch();click("会话");click("雾里有什么？");waitTitle("守灯人");
        ui(()->{editor().setText("slow");return null;});click("发送");
        await("long stream",8000,()->activity.scroll.getScrollY()>activity.px(380));
        ui(()->{activity.scroll.scrollTo(0,10);return null;});SystemClock.sleep(950);
        check(ui(()->activity.scroll.getScrollY()==10),"stream scrolled while reading");
        click("停止生成");click("管理会话");click("角色与提示词");click("编辑 守灯人");
        click("删除预设");click("确认删除");click("默认助手");
        waitTitle("守灯人");
        check(ui(()->"当前角色 ChatAir".contentEquals(activity.root.title.getContentDescription())),
                "removed preset did not revert to default");
        click("返回");waitTitle("会话");click("返回");settled("home");
        click("工具箱");click("AI 生图");click("9:16");click("最高");
        ui(()->{editor().setText("测试海面");return null;});click("生成一张");
        waitTitle("2016 × 3584");click("放大图片");click("轻点返回");waitTitle("2016 × 3584");
        results.putString("stream","\nPASS discovery, role CRUD, ASR, editable history, scroll lock, image preview");
    }
    private void liveFlow()throws Exception{
        // The fixture starts speaking after 30 microphone blocks. A busy first render
        // can span that entire interval, so observe the actual title changes from dial.
        ArrayList<String> states=new ArrayList<>();
        ui(()->{
            View button=find(activity.root,v->"实时通话".equals(v.getContentDescription()));
            check(button!=null && button.isShown() && button.performClick(),"dial");
            TextView status=(TextView)find(activity.root,v->v instanceof TextView
                    && "正在连接".contentEquals(((TextView)v).getText()));
            check(status!=null,"missing connecting title");
            status.addTextChangedListener(new android.text.TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                public void onTextChanged(CharSequence s,int start,int before,int count){states.add(s.toString());}
                public void afterTextChanged(android.text.Editable s){}
            });
            return null;
        });
        await("initial listening title",6000,()->states.contains("正在聆听"));
        waitTitle("正在回答");
        check(ui(()->states.indexOf("正在聆听")<states.indexOf("你在说话")),"listening out of order");
        View overlay=ui(()->(View)find(activity.root,v->v instanceof LiveOrb).getParent());
        check(ui(overlay::getKeepScreenOn),"screen timeout during playback");
        waitTitle("正在聆听");
        check(ui(()->(activity.illustration!=null)==(find(activity.root,v->v instanceof CallBackdrop && v.isShown())!=null)),
                "active call backdrop disagrees with theme");
        await("revised input transcript",3500,()->hasText("我  今天海边有雾吗？从这里能看到远处的灯塔和渔船吗？"));
        await("assistant transcript",5000,()->hasContaining("助手  雾正在散，能看见灯塔了。"));
        click("静音");waitTitle("已静音");
        check(ui(overlay::getKeepScreenOn),"screen timeout while muted");
        click("取消静音");
        click("挂断");await("return to wave",4000,()->homeWaveReady());
        check(!ui(overlay::getKeepScreenOn),"screen held after hangup");
        click("实时通话");waitTitle("正在回答");
        LiveOrb orb=ui(()->(LiveOrb)find(activity.root,v->v instanceof LiveOrb));
        check(orb!=null && "通话光球，轻触打断回答".contentEquals(orb.getContentDescription()),"missing interrupt target");
        await("audible reply drives orb",1800,()->orb.audio.visualLevel(orb.audio.visual(),SystemClock.uptimeMillis())>.03f);
        long down=SystemClock.uptimeMillis();
        finger(orb,down,MotionEvent.ACTION_DOWN,.62f,.51f);
        check(orb.audio.visual()==MossLive.ANSWER,"press interrupted before click");
        finger(orb,down,MotionEvent.ACTION_UP,.62f,.51f);
        waitTitle("正在聆听");
        click("挂断");await("second return",4000,()->homeWaveReady());
    }

    private void callScreenFlow(WatchStore db)throws Exception{
        db.prefs.edit().putBoolean("eco",true).apply();
        try{
            runner.runOnMainSync(activity::refreshEffects);
            click("实时通话");
            LiveOrb orb=ui(()->(LiveOrb)find(activity.root,v->v instanceof LiveOrb));
            View overlay=ui(()->(View)orb.getParent());
            check(ui(()->!activity.waveEnabled && overlay.isShown() && overlay.getKeepScreenOn()),
                    "screen timeout when dialing in eco mode");
            waitTitle("正在聆听");
            click("通话音量");
            check(ui(()->hasDescription("助手音量") && overlay.getKeepScreenOn()),"volume panel wake request");
            click("切换音色");
            runner.runOnMainSync(activity::refreshEffects);
            check(ui(()->hasDescription("关闭音色选择") && overlay.getKeepScreenOn()),"voice panel wake request");
            runner.runOnMainSync(()->orb.audio.fail("模拟断线"));
            waitTitle("通话结束");
            check(!ui(overlay::getKeepScreenOn),"screen held after failed call");
            click("重试");
            check(ui(overlay::getKeepScreenOn),"retry did not restore wake request");
            waitTitle("正在聆听");
            close();
            check(ui(()->!overlay.isAttachedToWindow() && !overlay.getKeepScreenOn()),"screen held after shutdown");
        }finally{db.prefs.edit().remove("eco").apply();}
    }

    private void checkChoices(String prefix,String[] names,int selected){
        for(int i=0;i<names.length;i++){
            String label=prefix+names[i];
            View choice=find(activity.content,v->label.equals(v.getContentDescription()));
            check(choice!=null && choice.isShown() && choice.isSelected()==(i==selected),
                    "wrong selection for "+label+" (expected "+names[selected]+")");
        }
    }
    private void checkCallChoices(CallDesign design,int look,int entry)throws Exception{
        ui(()->{
            checkChoices("通话样式 ",design.looks,look);
            checkChoices("接通动作 ",design.entries,entry);
            check(hasText(design.lookNotes[look]) && hasText(design.entryNotes[entry]),
                    "preview descriptions did not follow selection");
            check(design.look(activity.db.prefs)==look && design.entry(activity.db.prefs)==entry,
                    "call selection not saved for "+design.theme);
            return null;
        });
    }
    private void openCallDesign(CallDesign design,int look,int entry)throws Exception{
        if(ThemePalette.active.id!=design.theme){
            click("视觉主题 "+ThemePalette.active.name);
            click(ThemePalette.get(design.theme).name);
            settled("设置");
        }
        check(CallDesign.active()==design,"wrong design after theme switch");
        click("通话动效 "+design.summary(activity.db.prefs));settled("通话动效");
        await("silent preview",1500,()->find(activity.content,v->v instanceof LiveOrb
                && v.isLaidOut() && v.isShown() && ((LiveOrb)v).audio==null
                && ((LiveOrb)v).duration==design.duration(entry))!=null);
        checkCallChoices(design,look,entry);
    }
    private Bitmap previewFrame()throws Exception{
        await("preview layout",1500,()->find(activity.content,v->v instanceof LiveOrb && v.isLaidOut())!=null);
        return ui(()->{
            View orb=find(activity.content,v->v instanceof LiveOrb && v.isLaidOut());
            Bitmap pixels=Bitmap.createBitmap(orb.getWidth(),orb.getHeight(),Bitmap.Config.ARGB_8888);
            orb.draw(new Canvas(pixels));
            return pixels;
        });
    }
    private void checkPreviewMotion(boolean moving)throws Exception{
        Bitmap before=previewFrame();
        SystemClock.sleep(210);
        check(before.sameAs(previewFrame())!=moving,moving?"replay is static":"animation running with motion off");
    }
    private void callDesignFlow()throws Exception{
        check(android.os.Build.MODEL.contains("sdk_")||android.os.Build.FINGERPRINT.contains("generic"),"emulator only");
        check(activity.db.prefs.getAll().isEmpty() && activity.db.chats.count()==0,"requires empty fixture profile");
        settled(PageTrail.HOME);
        activity.db.prefs.edit().putInt("orbLook",3).putInt("orbit",2).apply();
        click("设置");settled("设置");
        // Each untouched theme inherits the old selection even after configuring the previous theme.
        int combinations=0;
        for(ThemePalette theme:ThemePalette.ALL){
            CallDesign d=CallDesign.forTheme(theme.id);
            openCallDesign(d,3,2);
            for(int look=0;look<d.looks.length;look++){
                click("通话样式 "+d.looks[look]);
                for(int entry=0;entry<d.entries.length;entry++){
                    click("接通动作 "+d.entries[entry]);
                    checkCallChoices(d,look,entry);
                    combinations++;
                }
            }
            int look=theme.id,entry=theme.id%d.entries.length;
            click("通话样式 "+d.looks[look]);click("接通动作 "+d.entries[entry]);
            click("重播通话动效");checkPreviewMotion(true);
            checkCallChoices(d,look,entry);
            check(activity.db.prefs.getInt(d.lookKey,-1)==look && activity.db.prefs.getInt(d.entryKey,-1)==entry,
                    "missing theme keys "+theme.name);
            click("返回");settled("设置");
        }
        check(activity.db.prefs.getInt("orbLook",-1)==3 && activity.db.prefs.getInt("orbit",-1)==2,
                "theme choices overwrote legacy preferences");
        close();launch();settled(PageTrail.HOME);
        click("设置");settled("设置");click("界面动效 开启");
        for(int i=ThemePalette.ALL.length-1;i>=0;i--){
            CallDesign d=CallDesign.forTheme(i);
            openCallDesign(d,i,i%d.entries.length);
            int look=(i+1)%d.looks.length,entry=(i+1)%d.entries.length;
            click("通话样式 "+d.looks[look]);click("接通动作 "+d.entries[entry]);
            checkCallChoices(d,look,entry);checkPreviewMotion(false);
            click("返回");settled("设置");
        }
        click("界面动效 关闭");
        results.putString("stream","\nPASS "+combinations+" call combinations, legacy choices, isolated themes, relaunch, silent replay, reduced motion");
    }

    private void captionFlow()throws Exception{
        CallDesign d=CallDesign.active();
        click("设置");openCallDesign(d,d.look(activity.db.prefs),d.entry(activity.db.prefs));
        for(String name:d.entries)click("接通动作 "+name);
        for(String name:d.looks)click("通话样式 "+name);
        checkCallChoices(d,d.looks.length-1,d.entries.length-1);
        click("返回");settled("设置");click("返回");settled("home");
        click("实时通话");
        check(ui(()->find(activity.root,v->v instanceof LiveOrb
                && ((LiveOrb)v).duration==d.duration(d.entries.length-1))!=null),"call ignored selected entry");
        SystemClock.sleep(600);click("挂断");
        check(ui(()->{
            View end=find(activity.root,v->"挂断".equals(v.getContentDescription()));
            return end==null || !end.isEnabled();
        }),"hangup was still active during reverse");
        await("reverse unfinished entry",3000,()->activity.art.moving());
        activity.db.prefs.edit().putBoolean("larger",true).apply();
        click("实时通话");waitTitle("正在聆听");waitTitle("正在回答");waitTitle("正在聆听");
        LiveCaptions stack=ui(()->(LiveCaptions)find(activity.root,v->v instanceof LiveCaptions));
        await("subtitle scrolling",2400,()->stack.getScrollY()>0&&!stack.canScrollVertically(1));
        ViewGroup lines=ui(()->(ViewGroup)stack.getChildAt(0));
        ui(()->{
            check(lines.getChildCount()==2,"transcripts duplicated");
            TextView user=(TextView)lines.getChildAt(0),assistant=(TextView)lines.getChildAt(1);
            check(user.getText().toString().endsWith("和渔船吗？"),"corrected input missing");
            check(user.getLineCount()>=2&&assistant.getLineCount()>=3,"long captions did not wrap");
            check(assistant.getText().toString().endsWith("蓝色的小渔船。"),"last caption missing");
            check(assistant.getBottom()-stack.getScrollY()<=stack.getHeight(),"clipped final caption");
            return null;
        });
        long hold=SystemClock.uptimeMillis();
        finger(stack,hold,MotionEvent.ACTION_DOWN,.5f,.5f);
        ui(()->{stack.snapshot(true,"hold","按住期间新到达的字幕应该在松手时继续跟随。",false);return null;});
        await("caption grew under finger",1200,()->stack.canScrollVertically(1));
        finger(stack,hold,MotionEvent.ACTION_UP,.5f,.5f);
        await("follow after stationary touch",1200,()->!stack.canScrollVertically(1));
        turn(1);SystemClock.sleep(260);
        int read=ui(stack::getScrollY);
        check(ui(()->stack.canScrollVertically(1)),"reading history with crown failed");
        ui(()->{stack.snapshot(true,"next","混排 ThisIsAVeryLongUnbrokenWordOnAnExtremelyNarrowScreen1234567890 末行。",false);return null;});
        SystemClock.sleep(330);
        check(ui(stack::getScrollY)==read,"new transcript stole reading position");
        for(int i=0;i<9 && ui(()->stack.canScrollVertically(1));i++){turn(-1);SystemClock.sleep(165);}
        await("at last line",1000,()->!stack.canScrollVertically(1));
        ui(()->{stack.snapshot(false,"takeover","短句",false);return null;});
        await("new caption for crown takeover",1000,()->stack.canScrollVertically(1));
        int position=ui(stack::getScrollY);
        turn(1);SystemClock.sleep(270);
        check(ui(stack::getScrollY)<position,"rotary input lost to automatic follow");
        for(int i=0;i<9 && ui(()->stack.canScrollVertically(1));i++){turn(-1);SystemClock.sleep(165);}
        ui(()->{stack.snapshot(false,"three","猜猜下一次亮灯会在什么时候？",false);return null;});
        SystemClock.sleep(360);
        check(ui(()->!stack.canScrollVertically(1)),"following did not resume");
        ui(()->{
            for(int n=4;n<19;n++)stack.snapshot(false,""+n,"轮次 "+n,false);
            stack.snapshot(false,"1","已经过期的内容",true);
            check(lines.getChildCount()==12,"caption history cap");return null;
        });
        ui(()->{stack.inputTurn("rev-new");stack.snapshot(false,"rev-new","修订先到",true);return null;});
        await("first-event input revision",1200,()->hasText("我  修订先到"));
        ui(()->{stack.snapshot(false,"rev-old","旧修订",true);return null;});
        SystemClock.sleep(120);
        check(ui(()->!hasText("我  旧修订")),"old input revision revived");
        click("挂断");await("end",3200,()->activity.art.moving());
        results.putString("stream","\nPASS theme call options, reverse interruption, large captions, corrections, follow, rotary reading, history cap");
    }
    private void dispatch(long down,int action,float x,float y,float secondX)throws Exception{
        int n=secondX<0?1:2;
        MotionEvent.PointerProperties[] ids=new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] points=new MotionEvent.PointerCoords[n];
        for(int i=0;i<n;i++){
            ids[i]=new MotionEvent.PointerProperties();ids[i].id=i;
            ids[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            points[i]=new MotionEvent.PointerCoords();points[i].pressure=1;
            points[i].x=i==0?x:secondX;points[i].y=y;
        }
        MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,n,ids,points,
                0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        try{ui(()->activity.dispatchTouchEvent(event));}finally{event.recycle();}
        SystemClock.sleep(22);
    }
    private void pinch()throws Exception{
        long t=SystemClock.uptimeMillis();
        dispatch(t,MotionEvent.ACTION_DOWN,156,228,-1);
        dispatch(t,MotionEvent.ACTION_POINTER_DOWN|256,156,228,222);
        for(int i=0;i<=20;i++)dispatch(t,MotionEvent.ACTION_MOVE,156-7*i,228,222+7*i);
        dispatch(t,MotionEvent.ACTION_POINTER_UP|256,16,228,362);
        dispatch(t,MotionEvent.ACTION_UP,16,228,-1);
    }
    private void galleryFlow()throws Exception{
        for(String[] sizes:Artwork.SIZES)for(String size:sizes){
            String[] pair=size.split("x");
            int w=Integer.parseInt(pair[0]),h=Integer.parseInt(pair[1]);
            ui(()->{
                ArtFrame frame=new ArtFrame(activity,w,h);
                frame.measure(View.MeasureSpec.makeMeasureSpec(326,View.MeasureSpec.AT_MOST),0);
                check(Math.abs(frame.getMeasuredWidth()-w*frame.getMeasuredHeight()/(float)h)<=1,"aspect "+size);
                return null;
            });
        }
        click("工具箱");click("AI 生图");click("9:16");click("最高");
        ui(()->{editor().setText("慢显海面");return null;});
        click("生成一张");settled("picture");
        ArtFrame pending=ui(()->(ArtFrame)find(activity.root,v->v instanceof ArtFrame));
        check(ui(()->pending!=null && pending.getWidth()<pending.getHeight() && !hasText("正在生成")),"portrait loading");
        waitTitle("2016 × 3584");
        check(ui(pending::isAttachedToWindow),"lost image during reveal");
        SystemClock.sleep(800);click("放大图片");SystemClock.sleep(600);
        ArtViewer full=ui(()->(ArtViewer)find(activity.root,v->v instanceof ArtViewer));
        pinch();
        results.putFloat("pinch",ui(full::magnification));
        if(android.os.Build.VERSION.SDK_INT>=29)
            results.putInt("systemSpan",android.view.ViewConfiguration.get(activity).getScaledMinimumScalingSpan());
        check(Math.abs(ui(full::magnification)-346f/66)<.05f,"pinch response");
        await("original region",3000,full::detailed);
        float zoom=ui(full::magnification);
        SystemClock.sleep(530);
        turn(-1);check(ui(full::magnification)>zoom,"rotary zoom");
        for(int i=0;i<6;i++)turn(-1);
        check(ui(full::magnification)==12,"zoom ceiling");
        for(int i=0;i<4;i++){
            long down=SystemClock.uptimeMillis();
            dispatch(down,MotionEvent.ACTION_DOWN,180,229,-1);
            for(int j=0;j<8;j++)dispatch(down,MotionEvent.ACTION_MOVE,180+(i%2==0?1:-1)*j*22,229+(i<2?1:-1)*j*29,-1);
            dispatch(down,MotionEvent.ACTION_UP,202,230,-1);
        }
        check(ui(full::isAttachedToWindow),"drag closed the viewer");
        for(int i=0;i<2;i++){
            long t=SystemClock.uptimeMillis();
            dispatch(t,MotionEvent.ACTION_DOWN,195,220,-1);
            dispatch(t,MotionEvent.ACTION_UP,195,220,-1);
            SystemClock.sleep(72);
        }
        await("double tap restore",1600,()->full.magnification()==1);
        SystemClock.sleep(500);
        long start=SystemClock.uptimeMillis();
        dispatch(start,MotionEvent.ACTION_DOWN,158,194,-1);
        dispatch(start,MotionEvent.ACTION_POINTER_DOWN|256,158,194,222);
        dispatch(start,MotionEvent.ACTION_MOVE,115,196,271);
        check(ui(full::magnification)>2,"short pinch below phone threshold");
        dispatch(start,MotionEvent.ACTION_MOVE,170,196,205);
        dispatch(start,MotionEvent.ACTION_POINTER_UP|256,170,196,205);
        dispatch(start,MotionEvent.ACTION_UP,170,196,-1);
        SystemClock.sleep(400);
        check(ui(()->full.isAttachedToWindow() && full.magnification()==1 && !full.detailed()),"reverse pinch or stale tile");
        click("轻点返回");await("overlay gone",1800,()->!full.isAttachedToWindow());
        click("再画一张");click("16:9");click("生成一张");settled("picture");
        check(ui(()->find(activity.root,v->v instanceof ArtFrame&&v.getWidth()>v.getHeight())!=null),"landscape loading");
        click("取消等待");settled("studio");
        ui(()->{editor().setText("测试失败");return null;});
        click("生成一张");click("返回修改");settled("studio");
        click("上次生成");waitTitle("2016 × 3584");
        results.putString("stream","\nPASS 15 aspect layouts, same canvas, pinch "+zoom+"x, region, rotary, 12x clamp, pan, double tap, reverse pinch, cancel and failure");
    }
    private void examplesForRecording(WatchStore db){
        String role="fixture";
        db.prefs.edit().putString("role.name."+role,"守灯人")
            .putString("role.prompt."+role,"你是灯塔的守灯人。用简短的对白和动作，和我一起续写海边的故事。").apply();
        seed(db.chats,"calc","数学","求解 5x+2=17","先移项，再除以 5。$x=\\frac{17-2}{5}=3$");
        seed(db.chats,"calc","数学","怎么验算？","代回原式。$5\\times3+2=17$左右两边相等。");
        db.chats.rename("calc","一元一次方程");
        WatchStore.Turn t=new WatchStore.Turn("自由问答","你也听见了吗？","tide");
        t.speaker="守灯人";t.body="我把灯调亮了一格。\n「听，雾里有船钟。」";
        db.chats.save(t);
        db.chats.rename("tide","雾港来信");
        db.chats.pin("tide",true);
        activity.profiles.assign(Profiles.thread("tide"),role);
        db.prefs.edit().commit();
    }

    private void launch() {
        Intent intent = new Intent(runner.getTargetContext(), MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity = (MainActivity) runner.startActivitySync(intent);
        runner.runOnMainSync(()->activity.getWindow().addFlags(
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
    }

    private void close() throws Exception {
        runner.runOnMainSync(activity::finish);
        await("activity finish", 6000, () -> activity.isDestroyed());
        activity = null;
    }

    private void checkConfig(WatchStore db) throws Exception {
        check("openai".equals(db.provider()) && URL.equals(db.base("openai"))
                && "watch-local-test".equals(db.model("openai")), "test profile missing");
        check("mock-only".equals(db.readKey("openai", URL)), "mock key round-trip");
        results.putBoolean("keyRead", true);
        try {
            db.readKey("openai", "https://different.invalid/");
            throw new AssertionError("key decrypted for another destination");
        } catch (javax.crypto.AEADBadTagException expected) {
            results.putBoolean("wrongEndpointRejected", true);
        }
    }

    private WatchStore.Turn savedTurn() {
        ChatHistory store=activity.db.chats;
        check(store.count()==1, "expected one conversation");
        ChatHistory.Chat chat=store.list(0,1).get(0);
        check(chat.turns==1,"expected one saved answer");
        WatchStore.Turn t = store.messages(chat.thread,0,1).get(0);
        check(QUESTION.equals(t.question) && !t.partial && t.body.contains("求解完成")
                && FormulaView.containsMath(t.body), "unexpected or incomplete saved answer");
        results.putInt("answerChars", t.body.length());
        return t;
    }

    private void settled(String route) throws Exception {
        await("settled " + route, 5500, () -> {
            PageMotion.Screen page = activity.root;
            if (!page.route.equals(route) || !page.isLaidOut() || activity.motion.running()) return false;
            check(((ViewGroup)page.getParent()).getChildCount() == 1, "outgoing screen still attached");
            check(page.getClipBounds()==null && !page.getClipToOutline() && page.getAlpha() == 1 && page.body.getAlpha() == 1
                    && page.controls.getAlpha() == 1 && page.getRotation() == 0
                    && page.body.getTranslationY() == 0, "transition properties leaked");
            if (page.title != null) check(page.title.getAlpha() == 1, "lost heading");
            return true;
        });
    }

    // Observe the actual child outline before each display frame, including the return
    // to a newly inflated parent whose background may not yet have been drawn.
    private final class Corners implements android.view.ViewTreeObserver.OnDrawListener {
        final android.graphics.Outline outline=new android.graphics.Outline();
        final Rect bounds=new Rect();
        int frames, square;
        float largest;
        @Override public void onDraw(){
            ViewGroup stage=(ViewGroup)activity.root.getParent();
            if(stage==null || stage.getChildCount()!=2)return;
            View child=stage.getChildAt(1);
            if(!child.getClipBounds(bounds))return;
            child.getOutlineProvider().getOutline(child,outline);
            if(!outline.getRect(bounds) || bounds.height()>=child.getHeight()*.64f)return;
            frames++;
            largest=Math.max(largest,outline.getRadius());
            if(outline.getRadius()<activity.px(12))square++;
        }
    }
    private void trace(String label,String action,String destination,int radius) throws Exception {
        Corners sample=new Corners();
        View decor=activity.getWindow().getDecorView();
        ui(()->{decor.getViewTreeObserver().addOnDrawListener(sample);return null;});
        try { click(action);settled(destination); }
        finally { ui(()->{decor.getViewTreeObserver().removeOnDrawListener(sample);return null;}); }
        results.putString(label,"frames="+sample.frames+" square="+sample.square+" radius="+sample.largest);
        check(sample.frames>0 && sample.square==0 && sample.largest>=activity.px(radius)-1,
                label+" outline "+results.getString(label));
    }
    private void cornerFlow() throws Exception {
        check(android.os.Build.VERSION.SDK_INT>=24,"outline inspection needs API 24");
        check(activity.db.chats.count()==0 && activity.db.prefs.getAll().isEmpty(),"requires empty fixture profile");
        settled(PageTrail.HOME);
        ui(()->{
            RevealCorners mask=new RevealCorners();
            android.graphics.Bitmap pixels=android.graphics.Bitmap.createBitmap(254,276,android.graphics.Bitmap.Config.ARGB_8888);
            Rect r=new Rect(11,13,243,263);
            for(int radius:new int[]{0,6,17,29,39,111}){
                pixels.eraseColor(android.graphics.Color.WHITE);
                mask.draw(new android.graphics.Canvas(pixels),r,radius);
                for(int y=0;y<pixels.getHeight();y++)for(int x=0;x<pixels.getWidth();x++){
                    float dx=radius-Math.min(x+.5f-r.left,r.right-x-.5f);
                    float dy=radius-Math.min(y+.5f-r.top,r.bottom-y-.5f);
                    float d=dx>0 && dy>0?(float)Math.hypot(dx,dy)-radius:-2;
                    if(Math.abs(d)<1.5f)continue; // antialiased lip
                    int color=d>0 && r.contains(x,y)?android.graphics.Color.BLACK:android.graphics.Color.WHITE;
                    int pixel=pixels.getPixel(x,y);
                    if(pixel!=color)throw new AssertionError("corner r="+radius+" x="+x+" y="+y+" d="+d+
                            " actual="+Integer.toHexString(pixel)+" expected="+Integer.toHexString(color));
                }
            }
            // Emulate a re-created button whose drawable has not been laid out yet.
            View control=find(activity.root,v->"工具箱".equals(v.getContentDescription()));
            Glass cold=(Glass)Glass.surface(activity,WatchUi.PANEL,70);
            cold.setCallback(control);
            int w=control.getWidth(),h=control.getHeight();
            check(cold.getBounds().isEmpty() && cold.corner(w,h)==h*.5f,"cold corner");
            control.getGlobalVisibleRect(r);
            int[] pos=new int[2];activity.root.getLocationInWindow(pos);r.offset(-pos[0],-pos[1]);
            android.graphics.Bitmap first=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c=new android.graphics.Canvas(first);c.translate(-r.left,-r.top);
            cold.flight(c,r,cold.corner(w,h),activity.root.getWidth(),activity.root.getHeight(),activity.root.strength,1);
            check(first.getPixel(0,0)==0 && first.getPixel(w/2,h/2)!=0,"cold pixels");
            cold.setBounds(0,0,w,h);
            android.graphics.Bitmap rest=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
            cold.draw(new android.graphics.Canvas(rest));
            check(first.sameAs(rest),"material changed after first draw");
            return null;
        });
        seed(activity.db.chats,"fog",MainActivity.FREE,"雾港来信","远处亮起了灯。");
        trace("toolsIn","工具箱","工具箱",38);
        trace("toolsOut","返回",PageTrail.HOME,38);
        trace("listIn","会话",PageTrail.CHATS,38);
        trace("cardIn","雾港来信",PageTrail.thread("fog"),29);
        trace("cardOut","返回",PageTrail.CHATS,29);
        check(ui(()->((Glass)find(activity.root,v->"雾港来信".equals(v.getContentDescription())).getBackground()).hasLens()),"selection lost");
        trace("selectedIn","雾港来信",PageTrail.thread("fog"),29);
        click("返回");await("return started",3000,()->activity.root.route.equals(PageTrail.CHATS) && activity.motion.running());
        ui(()->{activity.motion.finish();return null;});settled(PageTrail.CHATS);
        check(ui(()->find(activity.root,v->"雾港来信".equals(v.getContentDescription())).getAlpha()==1),"interrupted card hidden");
        trace("listOut","返回",PageTrail.HOME,38);
        results.putString("stream","\nPASS rounded glass and selected card, both directions and interruption "+results);
    }

    private void lensFlow() throws Exception {
        settled(PageTrail.HOME);
        View mic=ui(()->find(activity.root,v->"语音输入".equals(v.getContentDescription())));
        View tools=ui(()->find(activity.root,v->"工具箱".equals(v.getContentDescription())));
        check(mic!=null && tools!=null,"home controls");
        ui(()->{
            check(((Glass)mic.getBackground()).hasLens() && ((Glass)tools.getBackground()).hasLens(),
                    "home glass is falling back to a static gradient");
            GlassField.Surface travel=activity.light.travel;
            travel.prepare(354,290,378,496);
            android.graphics.Bitmap buffer=travel.patch;
            check(travel.patchBounds.width()==234 && travel.patchBounds.height()==116,
                    "moving lens lost full-resolution sampling");
            for(int width:new int[]{78,151,326,99,354}){
                travel.prepare(width,72,378,496);
                check(travel.patch==buffer,"resizing allocated another sample bitmap");
                check(travel.patchBounds.width()>=GlassField.sampleColumns(width,378),
                        "sample grid shrank below the resting density");
            }
            return null;
        });
        for(View b:new View[]{mic,tools}){
            long start=SystemClock.uptimeMillis();
            finger(b,start,MotionEvent.ACTION_DOWN,.95f,.95f);
            SystemClock.sleep(220);
            bounded(b);
            float first=ui(b::getTranslationX);
            finger(b,start,MotionEvent.ACTION_MOVE,.02f,.05f);
            SystemClock.sleep(100);
            bounded(b);
            check(ui(b::getTranslationX)<first-1,"finger did not move the glass");
            finger(b,start,MotionEvent.ACTION_CANCEL,0,0);
            await("cancel settled",1000,()->b.getScaleX()==1 && b.getScaleY()==1 &&
                    b.getTranslationX()==0 && b.getTranslationY()==0);
        }
        ui(()->{
            Glass glass=(Glass)tools.getBackground();
            int w=tools.getWidth(),h=tools.getHeight();
            android.graphics.Bitmap resting=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Bitmap moving=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
            glass.draw(new android.graphics.Canvas(resting));
            Rect r=new Rect();tools.getGlobalVisibleRect(r);
            int[] page=new int[2];activity.root.getLocationInWindow(page);r.offset(-page[0],-page[1]);
            android.graphics.Canvas c=new android.graphics.Canvas(moving);
            c.translate(-r.left,-r.top);
            glass.flight(c,r,glass.corner(),activity.root.getWidth(),activity.root.getHeight(),activity.root.strength,1);
            check(resting.sameAs(moving),"first frame changed the glass material");
            check(resting.getPixel(w/2,h/2)!=resting.getPixel(w/4,h/4),"flat material");
            return null;
        });
        click("工具箱");
        await("glass flight",2000,()->activity.motion.running() && activity.root.getClipBounds()!=null);
        check(ui(()->activity.root.getForeground()==null),"solid veil hides moving glass");
        settled("工具箱");
        click("返回");settled(PageTrail.HOME);
        check(ui(()->find(activity.root,v->"工具箱".equals(v.getContentDescription())).getAlpha()==1),"hidden glass");
        check(Orbit.ENTER<=1300 && Orbit.EXIT<=950,"slow morph");
        results.putString("stream","\nPASS constrained press/drag/cancel, glass flight and return");
    }
    private void finger(View b,long start,int action,float x,float y)throws Exception{
        ui(()->{
            MotionEvent e=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,x*b.getWidth(),y*b.getHeight(),0);
            try{b.dispatchTouchEvent(e);}finally{e.recycle();}
            return null;
        });
    }
    private void bounded(View b)throws Exception{
        ui(()->{
            android.graphics.RectF rect=new android.graphics.RectF(0,0,b.getWidth(),b.getHeight());
            for(View v=b;v!=activity.root;){
                View parent=(View)v.getParent();
                v.getMatrix().mapRect(rect);
                rect.offset(v.getLeft()-parent.getScrollX(),v.getTop()-parent.getScrollY());
                check(rect.left>=-.01f && rect.top>=-.01f && rect.right<=parent.getWidth()+.01f
                    && rect.bottom<=parent.getHeight()+.01f,"clipped "+b.getContentDescription()+" "+rect+" in "+parent.getWidth()+"x"+parent.getHeight());
                v=parent;
            }
            return null;
        });
    }

    private void waveFlow() throws Exception {
        check(activity.db.prefs.getAll().isEmpty() && activity.db.chats.count()==0,"needs blank profile");
        settled(PageTrail.HOME);
        AirArt first=activity.art;
        await("ambient wave past old intro",6500,()->first.moving() && activity.waveTime>1650);
        long tick=ui(()->activity.waveTime);
        await("ambient frame",1800,()->activity.waveTime>tick+140);
        // Jump past the old 14-second throttle, then count actual rendered frames.
        java.util.concurrent.atomic.AtomicInteger frames=new java.util.concurrent.atomic.AtomicInteger();
        android.view.ViewTreeObserver.OnDrawListener count=frames::incrementAndGet;
        ui(()->{activity.waveTime=32000;first.getViewTreeObserver().addOnDrawListener(count);return null;});
        SystemClock.sleep(1300);
        ui(()->{first.getViewTreeObserver().removeOnDrawListener(count);return null;});
        results.putInt("framesIn1300ms",frames.get());
        check(frames.get()>=42,"idle wave fell below 32 fps: "+frames.get()+" draws in 1300ms");
        click("实时通话");click("挂断");SystemClock.sleep(820);
        click("设置");
        settled("设置");
        long frozen=ui(()->activity.waveTime);
        SystemClock.sleep(300);
        check(ui(()->!first.moving() && activity.waveTime==frozen && !first.isAttachedToWindow()),"old wave ticking");
        click("返回");
        settled(PageTrail.HOME);
        await("resume wave",2500,()->activity.art!=first && activity.art.moving() && activity.waveTime>frozen);
        click("设置");settled("设置");click("省电模式 关闭");click("返回");settled(PageTrail.HOME);
        check(ui(()->!activity.art.moving() && !activity.waveEnabled),"eco draws");
        click("设置");click("省电模式 开启");click("界面动效 开启");click("返回");settled(PageTrail.HOME);
        long disabled=ui(()->activity.waveTime);
        click("实时通话");click("挂断");SystemClock.sleep(820);
        SystemClock.sleep(300);
        check(ui(()->!activity.art.moving() && activity.waveTime==disabled),"disabled still draws");
        click("设置");click("界面动效 关闭");click("返回");settled(PageTrail.HOME);
        await("re-enable wave",2500,()->activity.art.moving() && activity.waveTime>disabled);
        results.putBoolean("stopAfterNavigation",true);
        results.putBoolean("resumeOnReturn",true);
        results.putBoolean("ecoAndDisabled",true);
        results.putLong("ambientMs",tick);
        results.putString("stream","\nPASS home wave "+results);
    }

    private void burstFlow()throws Exception{
        WatchStore db=activity.db;
        check(db.prefs.getAll().isEmpty() && db.chats.count()==0,"needs blank profile");
        db.configure("openai",URL,"watch-local-test","mock-only",false);
        db.prefs.edit().putBoolean("showThoughts",true).apply();
        settled("home");click("设置");click("回答节奏 自然");click("节奏 舒缓");
        click("返回");click("回答节奏 舒缓");click("节奏 自然");click("返回");click("返回");
        settled("home");click("打字提问");
        ui(()->{editor().setText("海水为什么是蓝色的？");activity.hideKeyboard();return null;});
        SystemClock.sleep(650);click("发送");
        await("burst in progress",5500,()->find(activity.content,v->v instanceof TextView &&
                ((TextView)v).getText().toString().startsWith("站在"))!=null);
        int[] max={0},steps={0};
        await("burst completed",15000,()->{
            View answer=find(activity.content,v->v instanceof TextView &&
                    ((TextView)v).getText().toString().startsWith("站在"));
            if(answer!=null){
                int n=((TextView)answer).length();
                if(n>max[0])steps[0]++;
                max[0]=n;
            }
            return activity.formula!=null;
        });
        check(steps[0]>8 && max[0]>100,"long response was not revealed gradually");
        checkThoughtOrder();
        await("typeset burst",8000,()->{
            View web=find(activity.formula,v->v instanceof WebView);
            View plain=activity.formula.getChildAt(0);
            float visible=plain.getVisibility()==View.VISIBLE?plain.getAlpha():0;
            if(web!=null)visible+=web.getAlpha();
            check(visible>=.9f,"answer blinked out while switching to typeset content");
            return web!=null && web.getAlpha()==1;
        });
        SystemClock.sleep(750);
        ui(()->{activity.scroll.smoothScrollTo(0,0);return null;});
        SystemClock.sleep(1100);
        ui(()->{editor().setText("再说一次 $x=1$");return null;});click("发送");
        click("显示全文");checkThoughtOrder();
        ChatHistory.IO.submit(()->{}).get(5,TimeUnit.SECONDS);
        java.util.List<WatchStore.Turn> turns=db.chats.messages(db.chats.list(0,1).get(0).thread,0,3);
        check(turns.size()==2 && !turns.get(1).partial && turns.get(1).body.equals(turns.get(0).body),
                "reading ahead lost content or marked a full answer as partial");
        check(turns.get(1).thought.isEmpty() && !turns.get(1).body.contains("光的吸收与散射"),"summary persisted");
        results.putString("stream","\nPASS long JSON, "+steps[0]+" visible samples, formula order, tap to reveal and exact save");
    }

    private void checkThoughtOrder() throws Exception {
        check(ui(()->{
            int index=activity.content.indexOfChild(find(activity.content,v->v instanceof ThoughtCard));
            int answer=activity.content.indexOfChild(activity.formula);
            return index>0 && answer==index+1;
        }),"thought must precede the current typeset answer, after its speaker");
    }

    private void reasoningFlow() throws Exception {
        WatchStore db=activity.db;
        check(db.prefs.getAll().isEmpty() && db.chats.count()==0,"needs blank profile");
        check("max".equals(db.reasoning().level) && !db.reasoning().show,"defaults");
        db.configure("deepseek",URL,"deepseek-flash","mock-only",false);
        click("设置");click("模型思考 max");settled("模型思考");
        click("思考强度 低");check("low".equals(db.reasoning().level),"low not applied");
        click("显示思考内容 关闭");
        close();launch();
        check(activity.db.reasoning().show && "low".equals(activity.db.reasoning().level),"preferences lost");
        click("设置");click("模型思考 低");click("思考强度 max");click("返回");click("返回");
        click("打字提问");typeQuestion();click("发送");
        waitTitle("正在思考…");
        await("answer + summary",18000,()->activity.formula!=null && hasText("思考内容"));
        checkThoughtOrder();
        click("展开思考内容");
        String summary="检验依据是等式的性质。为确认解有效，可以将结果代回原方程，检查左右两边是否相等。";
        waitTitle(summary);
        click("收起思考内容");
        ChatHistory.IO.submit(()->{}).get(5,TimeUnit.SECONDS);
        WatchStore.Turn saved=savedTurn();
        check(saved.thought.isEmpty() && !saved.body.contains("检验依据")
                && !activity.db.chats.context(saved.thread).toString().contains("检验依据"),"thought persisted");
        click("重新回答最新问题");
        waitTitle("正在思考…");
        click("展开思考内容");
        awaitAnswerFinished();
        checkThoughtOrder();
        check(ui(()->hasText("思考内容") && hasText(summary) && hasDescription("收起思考内容")),
                "retry lost the expanded summary when the answer finished");
        click("收起思考内容");
        WatchStore.Turn retry=savedTurn();
        check(retry.id==saved.id && retry.thought.isEmpty() && !retry.body.contains("检验依据")
                && !activity.db.chats.context(saved.thread).toString().contains("检验依据"),
                "retry changed the message ID or persisted a summary");
        results.putBoolean("retrySummary",true);
        ui(()->{editor().setText("验算");return null;});
        click("发送");
        await("clean follow-up",18000,()->activity.formula!=null && hasText("思考内容")
                && find(activity.root,v->"发送".equals(v.getContentDescription())&&v.isShown())!=null);
        ChatHistory.IO.submit(()->{}).get(5,TimeUnit.SECONDS);
        check(activity.db.chats.chat(saved.thread).turns==2,"follow-up failed");
        checkThoughtOrder();
        close();launch();
        click("设置");click("模型思考 max");click("显示思考内容 开启");click("返回");click("返回");
        click("打字提问");typeQuestion();click("发送");
        await("hidden answer",18000,()->activity.formula!=null);
        check(ui(()->find(activity.root,v->v instanceof ThoughtCard)==null),"hidden summary mounted");
        check(!activity.db.reasoning().show && "max".equals(activity.db.reasoning().level),"toggle changed max");
        results.putBoolean("maxInBriefMode",true);
        results.putBoolean("savedPreferences",true);
        results.putBoolean("expandCollapse",true);
        results.putBoolean("noThoughtInHistoryOrFollowup",true);
        results.putBoolean("offHides",true);
        results.putString("stream","\nPASS reasoning "+results);
    }

    private void motionFlow() throws Exception {
        if (!activity.db.prefs.getAll().isEmpty() || activity.db.chats.count()!=0) {
            results.putString("stream","\nSKIP motion needs an empty test profile");
            return;
        }
        settled(PageTrail.HOME);
        // During an expanding card reveal, the lower screen must remain visible
        // even on the frame where the upper screen starts covering its content.
        View decor=activity.getWindow().getDecorView();
        class Coverage implements android.view.ViewTreeObserver.OnDrawListener {
            int opening,closing,uncovered,overlap;
            @Override public void onDraw(){
                ViewGroup stage=(ViewGroup)activity.root.getParent();
                if(stage==null || stage.getChildCount()!=2)return;
                View base=stage.getChildAt(0),top=stage.getChildAt(1);
                if(top.getClipBounds()==null)return;
                if(top==activity.root)opening++;else closing++;
                if(top.getAlpha()<1 && ((PageMotion.Screen)top).controls.getAlpha()>0)overlap++;
                if(!top.getClipToOutline() || base.getVisibility()!=View.VISIBLE || base.getAlpha()!=1
                        || base.getWidth()!=stage.getWidth() || base.getHeight()<stage.getHeight())uncovered++;
            }
        }
        Coverage frames=new Coverage();
        ui(()->{decor.getViewTreeObserver().addOnDrawListener(frames);return null;});
        try {
            click("工具箱");settled("工具箱");
            click("返回");settled(PageTrail.HOME);
            click("工具箱");
            await("live shared element", 3500, () -> activity.motion.running()
                    && activity.root.getClipBounds()!=null && activity.root.title.getAlpha()==0);
            click("返回");
            settled(PageTrail.HOME);
        } finally {
            ui(()->{decor.getViewTreeObserver().removeOnDrawListener(frames);return null;});
        }
        results.putString("coverage","open="+frames.opening+" close="+frames.closing+" gaps="+frames.uncovered+" overlap="+frames.overlap);
        check(frames.opening>0 && frames.closing>0 && frames.uncovered==0 && frames.overlap==0,
                results.getString("coverage"));
        results.putBoolean("interrupted",true);
        click("设置");
        settled("设置");
        click("表冠设置");
        settled("表冠设置");
        PageMotion.Screen crownPage=activity.root;
        click("滚动方向 标准");click("灵敏度 中");
        click("滚动方向 反向");click("灵敏度 高");click("灵敏度 低");
        check(ui(()->activity.root==crownPage && !activity.motion.running()
                && activity.db.prefs.getInt("speed",0)==1 && !activity.db.enabled("reverse",true)),
                "crown setting did not update in place");
        results.putBoolean("inPlaceCrownSettings",true);
        click("返回");
        settled("设置");
        int y=ui(()->{activity.scroll.scrollTo(0,activity.px(141));return activity.scroll.getScrollY();});
        click("界面动效 开启");
        check(ui(()->activity.scroll.getScrollY()==y && !activity.animate()),"motion toggle moved the list");
        openCallDesign(CallDesign.active(),0,0);
        checkPreviewMotion(false);
        click("返回");settled("设置");
        click("返回");
        check(ui(()->!activity.motion.running()),"motion disabled but still animating");
        settled(PageTrail.HOME);
        click("设置");settled("设置");
        click("界面动效 关闭");click("省电模式 关闭");
        click("表冠设置");
        check(ui(()->!activity.motion.running() && !activity.animate()),"eco animation");
        click("返回");click("省电模式 开启");
        check(ui(activity::animate),"animations not restored");
        results.putBoolean("energyAndMotion",true);
        click("服务与模型 未配置");settled("服务与模型");
        click(WatchStore.TITLES[0]);settled(WatchStore.TITLES[0]);
        PageMotion.Screen secret=activity.root;
        click("返回");
        check(ui(()->secret.body.getChildCount()==0),"outgoing form was retained");
        settled("服务与模型");
        results.putBoolean("privateFormRemoved",true);
        click("返回");settled("设置");
        click("返回");settled(PageTrail.HOME);
        for(int i=0;i<8;i++)seed(activity.db.chats,"s"+i,"翻译","日常英语 "+i,"短句 "+i);
        click("会话");settled(PageTrail.CHATS);
        int mark=ui(()->{activity.scroll.scrollTo(0,activity.px(261));return activity.scroll.getScrollY();});
        click("日常英语 4");settled(PageTrail.thread("s4"));
        click("返回");settled(PageTrail.CHATS);
        check(ui(()->activity.scroll.getScrollY()==mark),"list lost its scroll position");
        results.putInt("restoredPx",mark);
        click("切换会话");settled(PageTrail.SWITCH);
        turn(-1);turn(-1);turn(1);
        waitTitle("5 / 8");
        settled(PageTrail.thread("s3"));
        results.putBoolean("rapidReverse",true);
        click("返回");settled(PageTrail.CHATS);
        click("返回");settled(PageTrail.HOME);
        results.putString("stream","\nPASS page motion "+results);
    }

    private Rect pinnedAction(String action) {
        View button=find(activity.root,v->action.equals(v.getContentDescription()));
        Rect rect=new Rect(),body=new Rect();
        check(button!=null && button.isClickable() && button.getGlobalVisibleRect(rect)
                && rect.height()==button.getHeight() && rect.width()==button.getWidth(),"clipped "+action);
        check(activity.scroll.getGlobalVisibleRect(body) && rect.bottom<=body.top,"context scrolled into messages");
        return rect;
    }

    private void contextPinFlow() throws Exception {
        ChatHistory db=activity.db.chats;
        check(db.count()==0,"contextPin needs an empty test profile");
        String id="context-pin";
        for(int i=1;i<=5;i++)seed(db,id,MainActivity.FREE,"问题 "+i,
                "这里是一条长回答。\n一\n二\n三\n四\n五\n六\n七\n八\n九\n十");
        ui(()->{activity.chats.open(id);return null;});
        settled(PageTrail.thread(id));
        Rect top=ui(()->{
            activity.scroll.scrollTo(0,0);
            return pinnedAction("重置上下文");
        });
        int distance=ui(()->{
            activity.scroll.scrollTo(0,activity.content.getHeight());
            check(top.equals(pinnedAction("重置上下文")),"reset moved at bottom");
            return activity.scroll.getScrollY();
        });
        check(distance>0,"no scroll range in contextPin fixture");
        click("重置上下文");
        await("undo pinned",4000,()->hasDescription("撤回上下文重置"));
        check(ui(()->top.equals(pinnedAction("撤回上下文重置"))),"undo moved");
        click("撤回上下文重置");
        await("reset pinned",4000,()->hasDescription("重置上下文"));
        check(ui(()->top.equals(pinnedAction("重置上下文"))),"reset moved after undo");
        check(db.chat(id).turns==5 && db.chat(id).contextStart==0 && db.chat(id).contextUndo==-1,"history after undo");
        results.putString("stream","\nPASS pinned context at "+top+", scrolled "+distance+"px");
    }

    private void sessionFlow() throws Exception {
        ChatHistory db=activity.db.chats;
        if(!activity.db.prefs.getAll().isEmpty() || db.count()!=0){
            results.putString("stream","\nSKIP sessions needs an empty test profile");
            return;
        }
        activity.db.configure("openai", URL, "watch-local-test", "mock-only", false);
        for(int i=1;i<=19;i++)seed(db,"a","数学","问题 "+i,"答案 "+i);
        seed(db,"b","物理","自由落体","忽略空气阻力。");
        seed(db,"c","翻译","稍后删除","delete later");
        click("会话");
        click("管理 问题 1");
        click("重命名");
        ui(()->{ editor().setText("数学复习");return null; });
        click("保存");
        click("管理 数学复习");
        click("置顶");
        waitTitle("会话");
        check(db.indexOf("a")==0 && db.chat("a").pinned,"pin");
        click("数学复习");
        waitTitle("答案 19");
        for(int n=16;n>=1;n-=3){
            click("更早记录");
            waitTitle("答案 "+n);
        }
        click("较新记录");
        waitTitle("答案 4");
        click("回到最新");
        waitTitle("答案 19");
        ui(()->{editor().setText("尚未发送");return null;});
        waitTitle("答案 19");
        click("切换会话");
        waitTitle("1 / 3");
        turn(-1);
        waitTitle("2 / 3");
        waitTitle("delete later");
        checkEditor("稍后删除","粘贴或输入原文","");
        waitTitle("delete later");
        click("切换会话");
        waitTitle("2 / 3");
        turn(1);
        waitTitle("答案 19");
        results.putBoolean("rotarySwitch",true);
        checkEditor("数学复习","输入方程或题目","尚未发送");
        results.putBoolean("draftIsolation",true);
        ui(()->{editor().setText("再算一次");return null;});
        click("发送");
        await("follow-up completed",18000,()->activity.formula!=null);
        ChatHistory.IO.submit(()->{}).get(5,TimeUnit.SECONDS);
        check(db.chat("a").turns==20 && db.chat("c").turns==1 && db.count()==3,"follow-up isolation");
        waitTitle("数学复习");
        click("返回");
        click("管理 稍后删除");
        click("删除会话");
        click("取消");
        check(db.count()==3,"cancel delete");
        click("删除会话");
        click("确认删除");
        waitTitle("会话");
        check(db.chat("c")==null && db.count()==2 && db.chat("b").turns==1,"confirmed deletion");
        close();
        launch();
        db=activity.db.chats;
        click("会话");
        click("管理 数学复习");
        check(db.chat("a").pinned && db.chat("a").turns==20 && db.chat("c")==null,"restart");
        click("取消置顶");
        waitTitle("会话");
        check(!db.chat("a").pinned,"unpin");
        click("返回");
        waitTitle("ChatAir");
        for(int i=0;i<11;i++)seed(db,"p"+i,"数学","公式 "+i,"内容 "+i);
        click("会话");
        click("下一页");
        waitTitle("自由落体");
        click("切换会话");
        waitTitle("13 / 13");
        turn(1);
        waitTitle("12 / 13");
        await("open previous page by crown",6000,()->activity.formula!=null && hasText("数学复习"));
        click("返回");
        results.putBoolean("rotaryAcrossPages",true);
        click("新建会话");
        checkEditor("输入问题","在这里打字…","");
        results.putInt("rounds",20);
        results.putBoolean("newChat",true);
        results.putBoolean("restart",true);
        results.putBoolean("renamePinUnpin",true);
        results.putBoolean("deleteCancelConfirm",true);
        results.putString("stream","\nPASS conversation UI "+results);
    }

    private void sessionModelFlow() throws Exception {
        WatchStore db=activity.db;
        check(db.prefs.getAll().isEmpty() && db.chats.count()==0,"requires empty fixture profile");
        db.configure("deepseek",URL,"deepseek-v4.1-flash","mock-only",false);
        db.configure("openai",URL,"watch-local-test","mock-only",false);
        check("openai".equals(db.provider())&&"watch-local-test".equals(db.model("openai"))
                &&"deepseek-v4.1-flash".equals(db.model("deepseek")),"global defaults");
        seed(db.chats,"legacy","数学","旧问题","旧回答");
        settled(PageTrail.HOME);
        click("会话");
        await("legacy global model tag",4000,()->activity.root.route.equals(PageTrail.CHATS)
                &&hasDescription("本会话模型 全局 · watch-local-test"));
        click("返回");settled(PageTrail.HOME);

        click("打字提问");
        check(ui(()->!hasText("本会话模型")),"thread model picker leaked onto new chat page");
        ui(()->{editor().setText("第一次提问");activity.hideKeyboard();return null;});
        click("发送");
        awaitAnswerFinished();
        ChatHistory.Chat first=db.chats.list(0,1).get(0);
        check(!"legacy".equals(first.thread),"new conversation missing");
        String thread=first.thread;
        check(first.modelProvider.isEmpty()&&first.modelName.isEmpty(),"new thread did not inherit global model");
        check("openai".equals(db.provider())&&"watch-local-test".equals(db.model("openai"))
                &&"deepseek-v4.1-flash".equals(db.model("deepseek")),"global model changed");
        check(db.chats.chat("legacy").modelProvider.isEmpty(),"legacy inherited flag changed");
        java.util.List<WatchStore.Turn> saved=db.chats.messages(thread,0,1);
        check(saved.size()==1&&saved.get(0).body.contains("求解完成"),"first answer missing");
        long firstTurnId=saved.get(0).id;

        check(ui(()->hasDescription("重新回答最新问题")),"latest question retry is not on chat page");
        click("会话记录");waitTitle("第一次提问");
        click("管理会话");waitTitle("管理会话");
        check(ui(()->hasText("本会话模型")),"thread model picker is not in manage screen");
        click("本会话模型 全局 · watch-local-test");waitTitle("本会话模型");
        click("DeepSeek · deepseek-v4.1-flash");waitTitle("管理会话");
        click("返回");
        await("chat page reopened",4000,()->activity.root.route.startsWith("thread/"));
        check("deepseek".equals(db.chats.chat(thread).modelProvider)
                &&"deepseek-v4.1-flash".equals(db.chats.chat(thread).modelName),"thread model not persisted");
        check(ui(()->hasDescription("重新回答最新问题")),"retry control missing after model selection");
        click("重新回答最新问题");
        awaitAnswerFinished();
        check(db.chats.chat(thread).turns==1,"retry created a duplicate turn");
        saved=db.chats.messages(thread,0,1);
        check(saved.size()==1&&saved.get(0).id==firstTurnId,"retry replaced a different turn");
        check(ui(()->activity.formula!=null&&find(activity.formula,v->v instanceof TextView
                &&((TextView)v).getText().toString().contains("第一次提问"))!=null),
                "retried turn disappeared from the open chat");

        ui(()->{editor().setText("第二次提问");activity.hideKeyboard();return null;});
        click("发送");
        awaitAnswerFinished();
        check(db.chats.chat(thread).turns==2,"follow-up not saved");
        saved=db.chats.messages(thread,0,1);
        check(saved.get(0).body.contains("验算"),"follow-up did not include prior context");

        click("管理会话");waitTitle("管理会话");
        check(ui(()->!hasDescription("重置上下文")&&!hasDescription("撤回上下文重置")),
                "context controls are still in manage screen");
        click("返回");
        await("chat page context control",4000,()->hasDescription("重置上下文"));
        click("重置上下文");
        await("context reset",4000,()->activity.db.chats.chat(thread).contextStart>0);
        check(ui(()->hasText("上下文已重置 · 历史保留")),"reset state not shown in chat page");
        check(db.chats.chat(thread).turns==2&&db.chats.messages(thread,0,10).size()==2,
                "history deleted by reset");
        check(db.chats.context("legacy",6).size()==2,"reset leaked to another thread");

        click("撤回上下文重置");
        await("context reset undo",4000,()->activity.db.chats.chat(thread).contextStart==0
                &&activity.db.chats.chat(thread).contextUndo==-1);
        check(ui(()->hasText("上下文带入最近对话")),"undo state not shown in chat page");
        click("重置上下文");
        await("context reset reapplied",4000,()->activity.db.chats.chat(thread).contextStart>0);

        check(ui(()->find(activity.root,v->v instanceof EditText)!=null),"chat editor disappeared after context reset");
        ui(()->{editor().setText("第三次提问");activity.hideKeyboard();return null;});
        click("发送");
        awaitAnswerFinished();
        check(db.chats.chat(thread).turns==3,"post-reset turn not saved");
        saved=db.chats.messages(thread,0,1);
        check(saved.get(0).body.contains("求解完成"),"reset context was not applied");
        check(db.chats.context(thread,6).size()==2,"post-reset context size");
        check(db.chats.messages(thread,0,10).size()==3,"reset lost earlier history");
        await("reset available after new turn",4000,()->hasDescription("重置上下文")
                && !hasDescription("撤回上下文重置"));
        check(db.chats.chat(thread).contextUndo==-1,"new turn left stale undo in storage");

        close();launch();
        db=activity.db;
        check("deepseek".equals(db.chats.chat(thread).modelProvider)&&db.chats.chat(thread).contextStart>0,
                "restart lost session settings");
        click("会话");
        await("custom model tag after restart",4000,()->activity.root.route.equals(PageTrail.CHATS)
                &&hasDescription("本会话模型 DeepSeek · deepseek-v4.1-flash"));
        click("第一次提问");
        waitTitle("第一次提问");
        click("管理会话");waitTitle("管理会话");
        check(ui(()->hasDescription("本会话模型 DeepSeek · deepseek-v4.1-flash")),"restart model state");
        click("返回");
        await("chat page after manage",4000,()->activity.root.route.startsWith("thread/")
                &&hasDescription("重置上下文"));
        check(ui(()->hasText("上下文已重置 · 仅发送新消息") && !hasDescription("撤回上下文重置")),
                "restart revived an expired undo");
        click("重置上下文");
        await("second reset",4000,()->hasDescription("撤回上下文重置"));
        check(db.chats.context(thread,6).isEmpty(),"second reset did not clear the latest context");
        click("撤回上下文重置");
        await("undo second reset",4000,()->hasDescription("重置上下文"));
        check(db.chats.context(thread,6).size()==2,"undo restored messages from before the first reset");
        results.putBoolean("resetAvailableAfterSend",true);
        click("返回");
        results.putBoolean("threadModel",true);
        results.putBoolean("globalUnchanged",true);
        results.putBoolean("modelIsolated",true);
        results.putBoolean("resetContext",true);
        results.putString("stream","\nPASS per-thread model and context reset "+results);
    }

    private void awaitAnswerFinished() throws Exception {
        await("answer finished",20000,()->activity.formula!=null
                &&find(activity.root,v->"发送".equals(v.getContentDescription())&&v.isShown())!=null);
        ChatHistory.IO.submit(()->{}).get(5,TimeUnit.SECONDS);
    }

    // Optional offline demonstration for a dedicated, empty emulator. Never seed a real profile.
    private void examples() throws Exception {
        ChatHistory h=activity.db.chats;
        if((!android.os.Build.FINGERPRINT.contains("generic") && !android.os.Build.MODEL.contains("sdk_"))
                || !activity.db.prefs.getAll().isEmpty() || h.count()!=0){
            results.putString("stream","\nSKIP examples requires empty emulator");
            return;
        }
        seed(h,"translation","翻译","日常英语","用英文说「我马上回来」可以说 I'll be right back.");
        seed(h,"physics","物理","动能与速度","质量一定时，动能与速度的平方成正比。");
        seed(h,"physics","物理","速度加倍呢？","动能变为原来的四倍。");
        seed(h,"chemistry","化学","氯化银沉淀","$$\\ce{Ag+ + Cl- -> AgCl v}$$");
        seed(h,"math","数学","求解 5x+2=17","先移项，再除以 5。$$x=\\frac{17-2}{5}=3$$");
        seed(h,"math","数学","怎么验算？","代回原式。$$5\\times3+2=17$$左右两边相等。");
        h.rename("math","一元一次方程");
        h.pin("math",true);
        check(h.count()==4,"examples");
        results.putString("stream","\nPASS seeded four local examples");
    }

    private static void seed(ChatHistory db,String thread,String mode,String question,String answer){
        WatchStore.Turn t=new WatchStore.Turn(mode,question,thread);
        t.body=answer;
        db.save(t);
    }

    private void waitTitle(String text) throws Exception {
        // Speaker playback adds the tap-to-interrupt hint to the same status.
        await(text,6000,()->hasText(text) || ("正在回答".equals(text) && hasText("正在回答 · 轻触打断")));
    }

    private void turn(int sign) throws Exception {
        ui(()->{
            long now=SystemClock.uptimeMillis();
            MotionEvent.PointerProperties properties=new MotionEvent.PointerProperties();
            properties.id=0;
            MotionEvent.PointerCoords coords=new MotionEvent.PointerCoords();
            boolean rotary=android.os.Build.VERSION.SDK_INT>=26;
            coords.setAxisValue(rotary?MotionEvent.AXIS_SCROLL:MotionEvent.AXIS_VSCROLL,sign);
            MotionEvent event=MotionEvent.obtain(now,now,MotionEvent.ACTION_SCROLL,1,
                    new MotionEvent.PointerProperties[]{properties},new MotionEvent.PointerCoords[]{coords},
                    0,0,1,1,0,0,rotary?InputDevice.SOURCE_ROTARY_ENCODER:InputDevice.SOURCE_MOUSE,0);
            try{ check(activity.dispatchGenericMotionEvent(event),"rotary event"); }
            finally{event.recycle();}
            return null;
        });
    }

    private void checkEditorFlow() throws Exception {
        Map<String, ?> prefs = activity.db.prefs.getAll();
        int historySize = activity.db.chats.count();
        if (ui(() -> find(activity.root, v -> "继续草稿".equals(v.getContentDescription())
                || v instanceof EditText) != null)) {
            results.putString("stream", "\nSKIP existing draft; data unchanged");
            return;
        }
        click("工具箱");
        click("数学");
        checkEditor("数学", "输入方程或题目", "");
        typeQuestion();
        click("返回");
        check(ui(() -> hasText("快捷工具箱")), "editor did not return to toolbox");
        click("返回");
        check(ui(() -> hasText("ChatAir")), "toolbox did not return home");
        click("继续草稿");
        checkEditor("数学", "输入方程或题目", QUESTION);
        results.putBoolean("mathDraftRestored", true);

        // Block external activity launch and return a synthetic recognition result.
        ui(() -> { editor().setSelection(2); return null; });
        ArrayList<String> words = new ArrayList<>();
        words.add("一元一次");
        Intent data = new Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, words);
        Instrumentation.ActivityMonitor monitor = runner.addMonitor(
                new IntentFilter(RecognizerIntent.ACTION_RECOGNIZE_SPEECH),
                new Instrumentation.ActivityResult(Activity.RESULT_OK, data), true);
        try {
            click("听写");
            check(monitor.getHits() == 1, "dictation intent missing");
            String expected = QUESTION.substring(0, 2) + words.get(0) + QUESTION.substring(2);
            await("dictation insertion at cursor", 4000, () -> expected.contentEquals(editor().getText()));
            results.putBoolean("mockDictation", true);
        } finally {
            runner.removeMonitor(monitor);
        }
        check(prefs.equals(activity.db.prefs.getAll()) && historySize == activity.db.chats.count(),
                "editor changed settings or history");
        results.putBoolean("unchanged", true);
        results.putString("stream", "\nPASS offline editor " + results);
    }

    private boolean hasText(String title) {
        return find(activity.root, v -> v instanceof TextView
                && title.contentEquals(((TextView) v).getText())) != null;
    }

    private boolean homeWaveReady() {
        return PageTrail.HOME.equals(activity.root.route) && activity.art != null && activity.art.isShown()
                && find(activity.root, v -> "挂断".equals(v.getContentDescription())) == null;
    }

    private boolean hasContaining(String text) {
        return find(activity.root, v -> v instanceof TextView
                && ((TextView) v).getText().toString().contains(text)) != null;
    }

    private boolean hasDescription(String description) {
        return find(activity.root, v -> v.getContentDescription()!=null
                && description.contentEquals(v.getContentDescription())) != null;
    }

    private EditText editor() {
        EditText field = (EditText) find(activity.root, v -> v instanceof EditText);
        check(field != null && field.isShown(), "question editor missing");
        return field;
    }

    private void checkEditor(String title, String hint, String text) throws Exception {
        ui(() -> {
            EditText field = editor();
            check(hasText(title) && hint.contentEquals(field.getHint()), "expected editor " + title);
            check(text.contentEquals(field.getText()), "unexpected editor content");
            return null;
        });
    }

    private void typeQuestion() throws Exception {
        ui(() -> {
            EditText editor = editor();
            check(editor.requestFocus(), "question editor focus");
            InputConnection ime = editor.onCreateInputConnection(new EditorInfo());
            check(ime != null && ime.commitText(QUESTION, 1)
                    && QUESTION.contentEquals(editor.getText()), "question input failed");
            return null;
        });
    }

    private void sendQuestion() throws Exception {
        click("打字提问");
        typeQuestion();
        click("发送");
        AtomicBoolean streamed = new AtomicBoolean();
        await("streamed answer", 25000, () -> {
            if (activity.formula!=null) return true;
            check(find(activity.root, v -> "返回编辑".equals(v.getContentDescription())) == null,
                    "request failed; verify loopback fixture and forwarding");
            View first = activity.content.getChildAt(activity.content.getChildCount()-1);
            if (first instanceof TextView) {
                String text = ((TextView) first).getText().toString();
                if (!text.isEmpty() && !"等待回复…".equals(text)) streamed.set(true);
            }
            return false;
        });
        check(streamed.get(), "no intermediate text; separate SSE chunks by at least 300 ms");
        ChatHistory.IO.submit(()->{}).get(5,TimeUnit.SECONDS);
        savedTurn();
        results.putBoolean("streamed", true);
    }

    private void verifyFormula(String stage) throws Exception {
        await(stage + " visible formula", 12000, () -> {
            FormulaView panel = activity.formula;
            if (panel == null || !panel.isShown()) return false;
            WebView web = (WebView) find(panel, v -> v instanceof WebView);
            if (web == null || !web.isShown() || web.getAlpha() != 1f
                    || web.getHeight() <= 0 || web.getHeight() != web.getLayoutParams().height
                    || panel.getHeight() < web.getHeight() || !web.getGlobalVisibleRect(new Rect())
                    || web.getTitle() == null || !web.getTitle().startsWith("math:")) return false;
            results.putInt(stage + "HeightPx", web.getHeight());
            return true;
        });
        AtomicBoolean rendered = new AtomicBoolean();
        await(stage + " KaTeX DOM", 6000, () -> {
            if (rendered.get()) return true;
            WebView web = (WebView) find(activity.formula, v -> v instanceof WebView);
            check(web != null, "formula fallback");
            web.evaluateJavascript("(function(){var host=document.getElementById('math');"
                    + "var k=host.querySelector('.katex-html');"
                    + "return !!(k && k.getBoundingClientRect().width>0 && k.getBoundingClientRect().height>0"
                    + " && !host.querySelector('.katex-error') && host.textContent.includes('求解完成')"
                    + " && Array.from(host.querySelectorAll('.math')).some(n=>n.textContent.endsWith('。'))"
                    + " && (!document.fonts || document.fonts.status==='loaded'));})()",
                    result -> rendered.set("true".equals(result)));
            return false;
        });
        results.putBoolean(stage + "KaTeX", true);
    }

    private void click(String title) throws Exception {
        await("button " + title, 5000, () -> find(activity.root,
                v -> title.equals(v.getContentDescription()) && v.isShown()) != null);
        ui(() -> {
            View button = find(activity.root, v -> title.equals(v.getContentDescription()));
            check(button != null && button.isShown() && button.performClick(), "button " + title);
            return null;
        });
    }

    private interface Match { boolean test(View view); }

    private static View find(View view, Match matches) {
        if (matches.test(view)) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View hit = find(group.getChildAt(i), matches);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private void await(String stage, int timeoutMs, Callable<Boolean> check) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        do {
            if (ui(check)) return;
            SystemClock.sleep(35);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("timeout waiting for " + stage);
    }

    private <T> T ui(Callable<T> task) throws Exception {
        FutureTask<T> result = new FutureTask<>(task);
        runner.runOnMainSync(result);
        return result.get(5, TimeUnit.SECONDS);
    }

    private static void check(boolean success, String message) {
        if (!success) throw new AssertionError(message);
    }
}
