package info.flyun.chatair.watch;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.ArrayList;
import static org.junit.Assert.*;

public final class AudioRoutePolicyTest {
    @Test public void communicationRoutePrefersHeadsetMicrophoneAndHonorsAvailableDevice() {
        LiveAudioPolicy.RouteDevice speaker = device(LiveAudioPolicy.Type.BUILTIN_SPEAKER, "");
        LiveAudioPolicy.RouteDevice wired = device(LiveAudioPolicy.Type.WIRED_HEADSET, "wired-1");
        LiveAudioPolicy.RouteDevice bluetooth = device(LiveAudioPolicy.Type.BLUETOOTH_SCO, "bt-1");
        assertSame(bluetooth, LiveAudioPolicy.chooseOutput(Arrays.asList(speaker, wired, bluetooth), true));
        assertSame(wired, LiveAudioPolicy.chooseOutput(Arrays.asList(speaker, wired), true));
        assertSame(speaker, LiveAudioPolicy.chooseOutput(Collections.singletonList(speaker), true));
    }

    @Test public void inputMatchesSelectedHeadsetAndFallsBackToBuiltInMic() {
        LiveAudioPolicy.RouteDevice headset = device(LiveAudioPolicy.Type.BLUETOOTH_SCO, "bt-1");
        LiveAudioPolicy.RouteDevice other = device(LiveAudioPolicy.Type.BLUETOOTH_SCO, "bt-2");
        LiveAudioPolicy.RouteDevice mic = device(LiveAudioPolicy.Type.BUILTIN_MIC, "watch");
        assertSame(headset, LiveAudioPolicy.chooseInput(headset, Arrays.asList(other, mic, headset)));
        LiveAudioPolicy.RouteDevice a2dp = device(LiveAudioPolicy.Type.BLUETOOTH_A2DP, "bt-1");
        assertSame(headset, LiveAudioPolicy.chooseInput(a2dp, Arrays.asList(mic, headset)));
        assertSame(mic, LiveAudioPolicy.chooseInput(device(LiveAudioPolicy.Type.USB_DEVICE, "usb"),
                Arrays.asList(mic, other)));
    }

    @Test public void firstWriteReroutedToHeadphonesReleasesMic() {
        LiveAudioPolicy.EchoGuard guard=new LiveAudioPolicy.EchoGuard();
        guard.beginWrite(LiveAudioPolicy.PlaybackRoute.SPEAKER, 0);
        guard.playback(LiveAudioPolicy.PlaybackRoute.EXTERNAL, 0, 32000,100);
        assertFalse(guard.protect(new byte[2],2,300));
    }

    @Test public void stalledOutputCannotMuteForever() {
        LiveAudioPolicy.EchoGuard guard=new LiveAudioPolicy.EchoGuard();
        guard.playback(LiveAudioPolicy.PlaybackRoute.SPEAKER, 0, 32000,100);
        guard.playback(LiveAudioPolicy.PlaybackRoute.SPEAKER, 0, 32000, 4999);
        assertFalse(guard.protect(new byte[2],2,5000));
        guard.playback(LiveAudioPolicy.PlaybackRoute.SPEAKER, 16000, 32000, 5010);
        assertTrue(guard.protect(new byte[2],2,5100));
    }

    @Test public void speakerProtectionIsIndependentOfAecAndStopsAfterDrainOrFlush() {
        for (LiveAudioPolicy.PlaybackRoute route : LiveAudioPolicy.PlaybackRoute.values()) {
            if (route == LiveAudioPolicy.PlaybackRoute.EXTERNAL) continue;
            LiveAudioPolicy.EchoGuard guard = new LiveAudioPolicy.EchoGuard();
            byte[] pcm = {1, 2, 3, 4};
            assertFalse(guard.protect(pcm, 4, 0));
            guard.playback(route, 0, 32000, 10);
            assertTrue(guard.protect(pcm, 2, 2000));
            assertArrayEquals(new byte[]{0, 0, 3, 4}, pcm);
            guard.playback(route, 0, 0, 2010);
            guard.playback(route, 0, 0, 2070);
            assertTrue(guard.protect(pcm, 4, 2010 + LiveAudioPolicy.EchoGuard.TAIL_MS - 1));
            assertArrayEquals(new byte[4], pcm);
            pcm[0]=12;
            assertFalse(guard.protect(pcm, 4, 2010 + LiveAudioPolicy.EchoGuard.TAIL_MS));
            assertEquals(12, pcm[0]);
        }
    }

    @Test public void firstWriteIsProtectedAndZeroWriteRestoresExactPreviousDeadline() {
        LiveAudioPolicy.EchoGuard guard = new LiveAudioPolicy.EchoGuard();
        byte[] pcm = {14, 22};
        long previous = guard.beginWrite(LiveAudioPolicy.PlaybackRoute.SPEAKER, 0);
        assertTrue(guard.protect(pcm, 2, 1));
        guard.cancelWrite(previous);
        assertFalse(guard.protect(pcm, 2, 2));
        guard.playback(LiveAudioPolicy.PlaybackRoute.SPEAKER, 0, 32000, 5);
        guard.playback(LiveAudioPolicy.PlaybackRoute.SPEAKER, 0, 0, 10);
        guard.cancelWrite(guard.beginWrite(LiveAudioPolicy.PlaybackRoute.UNKNOWN, 0));
        assertTrue(guard.protect(pcm, 2, 11));
        assertFalse(guard.protect(pcm, 2, 10+LiveAudioPolicy.EchoGuard.TAIL_MS));
        guard.beginWrite(LiveAudioPolicy.PlaybackRoute.EXTERNAL, 0);
        assertFalse(guard.protect(pcm, 2, 500));
    }

    @Test public void headsetKeepsDuplexExceptResidualWatchSpeakerTail() {
        LiveAudioPolicy.EchoGuard guard = new LiveAudioPolicy.EchoGuard();
        byte[] pcm = {12, 33};
        guard.playback(LiveAudioPolicy.PlaybackRoute.EXTERNAL, 0, 32000, 50);
        assertFalse(guard.protect(pcm, 2, 60));
        assertArrayEquals(new byte[]{12, 33}, pcm);
        guard.playback(LiveAudioPolicy.PlaybackRoute.SPEAKER, 0, 32000, 70);
        guard.playback(LiveAudioPolicy.PlaybackRoute.EXTERNAL, 0, 32000, 80);
        assertTrue(guard.protect(pcm, 2, 100));
        assertFalse(guard.protect(pcm, 2, 80 + LiveAudioPolicy.EchoGuard.TAIL_MS));
    }

    @Test public void a2dpIsSelectedForMediaWhenAbsentFromCommunicationCandidates() {
        LiveAudioPolicy.RouteDevice a2dp = device(LiveAudioPolicy.Type.BLUETOOTH_A2DP, "bt-a2dp");
        LiveAudioPolicy.RouteDevice speaker = device(LiveAudioPolicy.Type.BUILTIN_SPEAKER, "watch");
        LiveAudioPolicy.RouteDevice sco = device(LiveAudioPolicy.Type.BLUETOOTH_SCO, "bt-a2dp");
        assertSame(a2dp, LiveAudioPolicy.chooseMediaOutput(Arrays.asList(a2dp, speaker), -1));
        assertSame(sco, LiveAudioPolicy.chooseCommunicationOutput(Arrays.asList(sco, speaker), -1));
        LiveAudioPolicy.RouteDevice headphones = device(LiveAudioPolicy.Type.WIRED_HEADPHONES, "wired");
        assertSame(headphones, LiveAudioPolicy.chooseOutput(Arrays.asList(a2dp, headphones, speaker), false, -1));
        assertSame(speaker, LiveAudioPolicy.chooseOutput(Collections.singletonList(speaker), true, -1));
    }

    @Test public void legacyDuplexPlaybackStaysOnSelectedHeadsetCommunicationProfile() {
        LiveAudioPolicy.RouteDevice a2dp = device(LiveAudioPolicy.Type.BLUETOOTH_A2DP, "bt-1");
        LiveAudioPolicy.RouteDevice sco = device(LiveAudioPolicy.Type.BLUETOOTH_SCO, "bt-1");
        LiveAudioPolicy.RouteDevice speaker = device(LiveAudioPolicy.Type.BUILTIN_SPEAKER, "watch");
        assertSame(sco, LiveAudioPolicy.chooseLegacyMediaOutput(Arrays.asList(a2dp, speaker, sco), sco));
        // The selected communication endpoint must also be present in the media
        // output inventory on legacy Android. The matching address also pairs
        // separate SCO and A2DP profiles for the same classical Bluetooth headset.
        assertSame(a2dp, LiveAudioPolicy.chooseLegacyMediaOutput(Arrays.asList(a2dp, speaker), sco));
        assertNull(LiveAudioPolicy.chooseLegacyMediaOutput(Arrays.asList(a2dp, speaker), null));
        LiveAudioPolicy.RouteDevice differentHeadset = device(LiveAudioPolicy.Type.BLUETOOTH_SCO, "bt-2");
        assertSame(a2dp, LiveAudioPolicy.chooseLegacyMediaOutput(
                Arrays.asList(a2dp, speaker, differentHeadset), sco));
        assertNull(LiveAudioPolicy.chooseLegacyMediaOutput(
                Arrays.asList(device(LiveAudioPolicy.Type.BLUETOOTH_A2DP, ""), speaker),
                device(LiveAudioPolicy.Type.BLUETOOTH_SCO, "")));
        assertNull(LiveAudioPolicy.chooseLegacyMediaOutput(
                Arrays.asList(device(LiveAudioPolicy.Type.BLE_HEADSET, "bt-1"), speaker), sco));
    }

    @Test public void selectedBluetoothInputMustMatchDeviceIdentityWhenKnown() {
        LiveAudioPolicy.RouteDevice expected = new LiveAudioPolicy.RouteDevice(
                LiveAudioPolicy.Type.BLUETOOTH_SCO, "headset-a", 11);
        LiveAudioPolicy.RouteDevice sameTypeOtherHeadset = new LiveAudioPolicy.RouteDevice(
                LiveAudioPolicy.Type.BLUETOOTH_SCO, "headset-b", 12);
        LiveAudioPolicy.RouteDevice matching = new LiveAudioPolicy.RouteDevice(
                LiveAudioPolicy.Type.BLUETOOTH_SCO, "headset-a", 13);
        assertFalse(LiveAudioPolicy.matchesInput(expected, sameTypeOtherHeadset));
        assertTrue(LiveAudioPolicy.matchesInput(expected, matching));
        assertTrue(LiveAudioPolicy.matchesInput(expected,
                device(LiveAudioPolicy.Type.BLUETOOTH_SCO, "headset-a")));
        LiveAudioPolicy.RouteDevice mic = device(LiveAudioPolicy.Type.BUILTIN_MIC, "watch");
        assertSame(mic, LiveAudioPolicy.chooseInput(expected, Arrays.asList(sameTypeOtherHeadset, mic)));
    }

    @Test public void playbackRouteFailsClosedForMixedSpeakerAndHeadset() {
        assertEquals(LiveAudioPolicy.PlaybackRoute.SPEAKER,
                LiveAudioPolicy.playbackRoute(Collections.singletonList(LiveAudioPolicy.Type.BUILTIN_SPEAKER)));
        assertEquals(LiveAudioPolicy.PlaybackRoute.EXTERNAL,
                LiveAudioPolicy.playbackRoute(Collections.singletonList(LiveAudioPolicy.Type.BLUETOOTH_A2DP)));
        assertEquals(LiveAudioPolicy.PlaybackRoute.MIXED, LiveAudioPolicy.playbackRoute(Arrays.asList(
                LiveAudioPolicy.Type.BUILTIN_SPEAKER, LiveAudioPolicy.Type.BLUETOOTH_A2DP)));
        assertEquals(LiveAudioPolicy.PlaybackRoute.UNKNOWN,
                LiveAudioPolicy.playbackRoute(Collections.emptyList()));
    }

    private static LiveAudioPolicy.RouteDevice device(LiveAudioPolicy.Type type, String address) {
        return new LiveAudioPolicy.RouteDevice(type, address);
    }
}
