package info.flyun.chatair.watch;

import android.media.*;
import android.os.Build;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import java.util.ArrayList;
import java.util.List;

/** Route playback independently while keeping capture on the matching headset microphone. */
final class CallOutput extends AudioDeviceCallback {
    private final MainActivity ui;
    private final MossLive call;
    private final AudioManager audio;
    private boolean watching,closed,changedCommunication,changedSpeaker,startedSco;
    private int oldMode;
    private boolean oldSpeakerphone,oldSco;
    private AudioDeviceInfo originalCommunication;
    private boolean scoReceiverRegistered;
    private final BroadcastReceiver scoReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(closed||call.closed()||!AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED.equals(intent.getAction()))return;
            int state=intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE,AudioManager.SCO_AUDIO_STATE_ERROR);
            if(state==AudioManager.SCO_AUDIO_STATE_CONNECTED||state==AudioManager.SCO_AUDIO_STATE_DISCONNECTED)
                ui.background(()->{
                    int generation=call.routeGeneration();
                    refresh();
                    if(generation==call.routeGeneration())call.audioRouteSettled();
                });
        }
    };

    CallOutput(MainActivity ui,MossLive call,AudioManager audio){
        this.ui=ui;this.call=call;this.audio=audio;
    }
    @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added){ui.background(this::refresh);}
    @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed){ui.background(this::refresh);}

    void start(){
        if(closed||call.closed())return;
        oldMode=audio.getMode();
        try{audio.setMode(AudioManager.MODE_IN_COMMUNICATION);}catch(RuntimeException ignored){}
        if(Build.VERSION.SDK_INT<31){
            try{oldSpeakerphone=audio.isSpeakerphoneOn();oldSco=audio.isBluetoothScoOn();}
            catch(RuntimeException ignored){}
        }else{
            try{originalCommunication=audio.getCommunicationDevice();}catch(RuntimeException ignored){}
        }
        try{audio.registerAudioDeviceCallback(this,ui.main);watching=true;}
        catch(RuntimeException ignored){}
        if(Build.VERSION.SDK_INT<31){
            try{
                IntentFilter filter=new IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED);
                if(Build.VERSION.SDK_INT>=33)ui.registerReceiver(scoReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
                else ui.registerReceiver(scoReceiver,filter);
                scoReceiverRegistered=true;
            }catch(RuntimeException ignored){}
        }
        refresh();
    }

    private void refresh(){
        if(closed||call.closed())return;
        try{
            List<AudioDeviceInfo> outputs=asList(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS));
            List<AudioDeviceInfo> communication=Build.VERSION.SDK_INT>=31
                    ?audio.getAvailableCommunicationDevices():outputs;
            AudioDeviceInfo current=Build.VERSION.SDK_INT>=31?audio.getCommunicationDevice():null;
            // Media playback must be allowed to select A2DP and other output-only
            // devices. They are intentionally absent from getAvailableCommunicationDevices
            // on API 31+, so treating that list as the complete output list pins the
            // AudioTrack to the watch speaker whenever an A2DP headset is connected.
            int currentId=current!=null&&isExternal(routeType(current))?current.getId():-1;
            AudioDeviceInfo communicationTarget=resolve(communication,
                    LiveAudioPolicy.chooseCommunicationOutput(policy(communication),currentId));
            AudioDeviceInfo selected;
            if(Build.VERSION.SDK_INT<31 && communicationTarget!=null
                    && !isBuiltInSpeaker(communicationTarget)){
                // Legacy Android uses one global communication route. Keep
                // playback on the same headset profile as the microphone.
                selected=resolve(outputs,LiveAudioPolicy.chooseLegacyMediaOutput(
                        policy(outputs),routeDevice(communicationTarget)));
                if(selected==null)selected=communicationTarget;
            }else selected=call.media
                    ?resolve(outputs,LiveAudioPolicy.chooseMediaOutput(policy(outputs),-1))
                    :communicationTarget;
            if(selected==null)selected=resolve(outputs,LiveAudioPolicy.chooseMediaOutput(policy(outputs),-1));
            if(communicationTarget==null && selected!=null && !isBuiltInSpeaker(selected))
                communicationTarget=resolve(communication,LiveAudioPolicy.chooseCommunicationOutput(
                        policy(communication),selected.getId()));
            if(communicationTarget!=null&&Build.VERSION.SDK_INT>=31
                    &&(current==null||current.getId()!=communicationTarget.getId())){
                if(audio.setCommunicationDevice(communicationTarget))changedCommunication=true;
            }
            if(Build.VERSION.SDK_INT<31)legacyRoute(communicationTarget);

            List<AudioDeviceInfo> inputs=asList(audio.getDevices(AudioManager.GET_DEVICES_INPUTS));
            AudioDeviceInfo input=resolve(inputs,LiveAudioPolicy.chooseInput(routeDevice(selected),policy(inputs)));
            call.audioRoute(selected,input);
        }catch(RuntimeException unavailable){call.audioRoute(null,null);}
    }

    private void legacyRoute(AudioDeviceInfo selected){
        if(selected==null)return;
        if(selected.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_SCO){
            if(!audio.isBluetoothScoOn()){
                audio.startBluetoothSco();audio.setBluetoothScoOn(true);startedSco=true;
            }
            if(audio.isSpeakerphoneOn()){audio.setSpeakerphoneOn(false);changedSpeaker=true;}
        }else{
            if(startedSco){audio.stopBluetoothSco();audio.setBluetoothScoOn(false);startedSco=false;}
            boolean speaker=isBuiltInSpeaker(selected);
            if(audio.isSpeakerphoneOn()!=speaker){audio.setSpeakerphoneOn(speaker);changedSpeaker=true;}
        }
    }

    private static List<AudioDeviceInfo> asList(AudioDeviceInfo[] devices){
        List<AudioDeviceInfo> result=new ArrayList<>();
        if(devices!=null)for(AudioDeviceInfo device:devices)if(device!=null)result.add(device);
        return result;
    }
    private static List<LiveAudioPolicy.RouteDevice> policy(List<AudioDeviceInfo> devices){
        List<LiveAudioPolicy.RouteDevice> result=new ArrayList<>();
        for(AudioDeviceInfo device:devices)
            result.add(routeDevice(device));
        return result;
    }
    private static AudioDeviceInfo resolve(List<AudioDeviceInfo> devices,LiveAudioPolicy.RouteDevice selected){
        if(selected==null)return null;
        for(AudioDeviceInfo device:devices)
            if(device.getId()==selected.id || (Build.VERSION.SDK_INT>=28 && device.getType()==androidType(selected.type)
                    && selected.address.equals(device.getAddress())))return device;
        return null;
    }
    private static LiveAudioPolicy.RouteDevice routeDevice(AudioDeviceInfo device){
        if(device==null)return null;
        // API 23-27 expose a stable device ID but no public route address.
        String address=Build.VERSION.SDK_INT>=28?device.getAddress():"";
        return new LiveAudioPolicy.RouteDevice(routeType(device),address,device.getId());
    }
    static LiveAudioPolicy.Type routeType(AudioDeviceInfo device){
        switch(device.getType()){
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:return LiveAudioPolicy.Type.BUILTIN_SPEAKER;
            case AudioDeviceInfo.TYPE_BUILTIN_MIC:return LiveAudioPolicy.Type.BUILTIN_MIC;
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:return LiveAudioPolicy.Type.WIRED_HEADSET;
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:return LiveAudioPolicy.Type.WIRED_HEADPHONES;
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:return LiveAudioPolicy.Type.BLUETOOTH_SCO;
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:return LiveAudioPolicy.Type.BLUETOOTH_A2DP;
            case AudioDeviceInfo.TYPE_USB_HEADSET:return LiveAudioPolicy.Type.USB_HEADSET;
            case AudioDeviceInfo.TYPE_USB_DEVICE:return LiveAudioPolicy.Type.USB_DEVICE;
            case AudioDeviceInfo.TYPE_HEARING_AID:return LiveAudioPolicy.Type.HEARING_AID;
            case AudioDeviceInfo.TYPE_BLE_HEADSET:return LiveAudioPolicy.Type.BLE_HEADSET;
            case AudioDeviceInfo.TYPE_BLE_SPEAKER:return LiveAudioPolicy.Type.BLE_SPEAKER;
            default:return LiveAudioPolicy.Type.OTHER;
        }
    }
    private static int androidType(LiveAudioPolicy.Type type){
        switch(type){
            case BUILTIN_SPEAKER:return AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
            case BUILTIN_MIC:return AudioDeviceInfo.TYPE_BUILTIN_MIC;
            case WIRED_HEADSET:return AudioDeviceInfo.TYPE_WIRED_HEADSET;
            case WIRED_HEADPHONES:return AudioDeviceInfo.TYPE_WIRED_HEADPHONES;
            case BLUETOOTH_SCO:return AudioDeviceInfo.TYPE_BLUETOOTH_SCO;
            case BLUETOOTH_A2DP:return AudioDeviceInfo.TYPE_BLUETOOTH_A2DP;
            case USB_HEADSET:return AudioDeviceInfo.TYPE_USB_HEADSET;
            case USB_DEVICE:return AudioDeviceInfo.TYPE_USB_DEVICE;
            case HEARING_AID:return AudioDeviceInfo.TYPE_HEARING_AID;
            case BLE_HEADSET:return AudioDeviceInfo.TYPE_BLE_HEADSET;
            case BLE_SPEAKER:return AudioDeviceInfo.TYPE_BLE_SPEAKER;
            default:return AudioDeviceInfo.TYPE_UNKNOWN;
        }
    }
    private static boolean isExternal(LiveAudioPolicy.Type type){
        return type!=LiveAudioPolicy.Type.BUILTIN_SPEAKER
                &&type!=LiveAudioPolicy.Type.BUILTIN_MIC&&type!=LiveAudioPolicy.Type.OTHER;
    }
    private static boolean isBuiltInSpeaker(AudioDeviceInfo device){
        return device!=null&&device.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
    }

    void close(){
        closed=true;
        if(watching)try{audio.unregisterAudioDeviceCallback(this);}catch(RuntimeException ignored){}
        if(scoReceiverRegistered)try{ui.unregisterReceiver(scoReceiver);}catch(RuntimeException ignored){}
        if(Build.VERSION.SDK_INT>=31){
            if(changedCommunication){
                try{
                    boolean restored=originalCommunication!=null&&audio.setCommunicationDevice(originalCommunication);
                    if(!restored)audio.clearCommunicationDevice();
                }catch(RuntimeException ignored){}
            }
        }else{
            try{
                if(startedSco){audio.stopBluetoothSco();audio.setBluetoothScoOn(oldSco);}
                if(changedSpeaker)audio.setSpeakerphoneOn(oldSpeakerphone);
            }catch(RuntimeException ignored){}
        }
        try{audio.setMode(oldMode);}catch(RuntimeException ignored){}
    }
}
