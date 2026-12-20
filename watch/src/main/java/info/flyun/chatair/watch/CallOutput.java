package info.flyun.chatair.watch;

import android.media.*;
import android.os.Build;

/** Choose hands-free output only when there is no external audio route. All binder
 * calls and restoration run on the same serial worker as CallPage.Route. */
final class CallOutput extends AudioDeviceCallback {
    private final MainActivity ui;
    private final MossLive call;
    private final AudioManager audio;
    private boolean changed,watching,closed;
    CallOutput(MainActivity ui,MossLive call,AudioManager audio){
        this.ui=ui;this.call=call;this.audio=audio;
    }
    @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added){
        for(AudioDeviceInfo device:added)if(device.isSink() && external(device))call.speaker=false;
        ui.background(this::refresh);
    }
    @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed){ui.background(this::refresh);}
    void start(){
        refresh();
        try{audio.registerAudioDeviceCallback(this,ui.main);watching=true;}
        catch(RuntimeException ignored){} // Some watch firmware lacks hotplug notifications.
    }
    private boolean external(AudioDeviceInfo d){
        switch(d.getType()){
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_USB_HEADSET:case AudioDeviceInfo.TYPE_USB_DEVICE:
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case AudioDeviceInfo.TYPE_BLE_HEADSET:case AudioDeviceInfo.TYPE_BLE_SPEAKER:
            case AudioDeviceInfo.TYPE_HEARING_AID:case AudioDeviceInfo.TYPE_LINE_ANALOG:
                return true;
            default:return false;
        }
    }
    private void refresh(){
        if(closed||call.closed())return;
        try{
            AudioDeviceInfo speaker=null;
            for(AudioDeviceInfo device:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
                if(external(device)){
                    call.speaker=false;restore();return;
                }
                if(device.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)speaker=device;
            }
            if(speaker==null){call.speaker=false;restore();return;}
            if(Build.VERSION.SDK_INT>=31){
                AudioDeviceInfo current=audio.getCommunicationDevice();
                if(current!=null && external(current)){call.speaker=false;return;}
                if(!changed && (current==null||current.getType()!=AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)){
                    for(AudioDeviceInfo d:audio.getAvailableCommunicationDevices()){
                        if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER){
                            changed=audio.setCommunicationDevice(d);break;
                        }
                    }
                }
                current=audio.getCommunicationDevice();
                call.speaker=current!=null && current.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
            }else{
                if(audio.isBluetoothScoOn()){call.speaker=false;return;}
                if(!audio.isSpeakerphoneOn()){
                    audio.setSpeakerphoneOn(true);changed=true;
                }
                call.speaker=audio.isSpeakerphoneOn();
            }
        }catch(RuntimeException unavailable){call.speaker=false;}
    }
    private void restore(){
        if(!changed)return;
        try{
            if(Build.VERSION.SDK_INT>=31)audio.clearCommunicationDevice();
            else audio.setSpeakerphoneOn(false);
        }catch(RuntimeException ignored){}
        changed=false;
    }
    void close(){
        closed=true;
        if(watching)try{audio.unregisterAudioDeviceCallback(this);}catch(RuntimeException ignored){}
        restore();
    }
}
