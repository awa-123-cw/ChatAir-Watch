package info.flyun.chatair.watch;

import java.util.List;

/** Pure routing decisions shared by the live audio setup and regression tests. */
final class LiveAudioPolicy {
    enum Type { BUILTIN_SPEAKER, BUILTIN_MIC, WIRED_HEADSET, WIRED_HEADPHONES,
        BLUETOOTH_SCO, BLUETOOTH_A2DP, BLE_HEADSET, USB_HEADSET, USB_DEVICE,
        HEARING_AID, BLE_SPEAKER, OTHER }
    enum PlaybackRoute { UNKNOWN, SPEAKER, EXTERNAL, MIXED }
    static final class RouteDevice {
        final Type type;
        final String address;
        final int id;
        RouteDevice(Type type, String address) { this(type, address, -1); }
        RouteDevice(Type type, String address, int id) {
            this.type = type; this.address = address == null ? "" : address; this.id = id;
        }
    }
    private LiveAudioPolicy() {}

    static RouteDevice chooseOutput(List<RouteDevice> devices, boolean communication) {
        RouteDevice wired = null, headphones = null, usb = null, sco = null, a2dp = null;
        RouteDevice bleHeadset = null, hearingAid = null, speaker = null, external = null;
        for (RouteDevice device : devices) {
            if (device == null) continue;
            if (device.type == Type.WIRED_HEADSET && wired == null) wired = device;
            else if (device.type == Type.WIRED_HEADPHONES && headphones == null) headphones = device;
            else if (device.type == Type.USB_HEADSET && wired == null) wired = device;
            else if (device.type == Type.USB_DEVICE && usb == null) usb = device;
            else if (device.type == Type.BLUETOOTH_SCO && sco == null) sco = device;
            else if (device.type == Type.BLUETOOTH_A2DP && a2dp == null) a2dp = device;
            else if (device.type == Type.BLE_HEADSET && bleHeadset == null) bleHeadset = device;
            else if (device.type == Type.HEARING_AID && hearingAid == null) hearingAid = device;
            else if (device.type == Type.BUILTIN_SPEAKER && speaker == null) speaker = device;
            else if (isExternal(device.type) && external == null) external = device;
        }
        if (communication) {
            if (sco != null) return sco;
            if (bleHeadset != null) return bleHeadset;
            if (wired != null) return wired;
            if (usb != null) return usb;
            if (hearingAid != null) return hearingAid;
            return external != null ? external : speaker;
        }
        if (wired != null) return wired;
        if (headphones != null) return headphones;
        if (usb != null) return usb;
        if (a2dp != null) return a2dp;
        if (hearingAid != null) return hearingAid;
        if (bleHeadset != null) return bleHeadset;
        if (sco != null) return sco;
        return external != null ? external : speaker;
    }

    static RouteDevice chooseOutput(List<RouteDevice> devices, boolean communication, int preferredId) {
        if (preferredId >= 0) {
            for (RouteDevice device : devices)
                if (device != null && device.id == preferredId) return device;
        }
        return chooseOutput(devices, communication);
    }

    static RouteDevice chooseMediaOutput(List<RouteDevice> outputs, int preferredId) {
        return chooseOutput(outputs, false, preferredId);
    }

    /**
     * Android versions before API 31 use one global communication route. When a
     * duplex headset route (SCO, wired, USB, or hearing aid) is selected for its
     * microphone, keep media playback on that same physical output instead of
     * preferring a separate A2DP endpoint.
     */
    static RouteDevice chooseLegacyMediaOutput(List<RouteDevice> outputs, RouteDevice communicationOutput) {
        if (communicationOutput == null) return null;
        for (RouteDevice device : outputs) {
            if (device == null) continue;
            if (communicationOutput.id >= 0 && device.id == communicationOutput.id) return device;
        }
        if (communicationOutput.address.isEmpty()) return null;
        for (RouteDevice device : outputs) {
            if (device == null) continue;
            if (communicationOutput.address.equals(device.address)
                    && sameOutputProfile(communicationOutput.type, device.type)) return device;
        }
        for (RouteDevice device : outputs) {
            if (device == null) continue;
            if (communicationOutput.address.equals(device.address)
                    && samePhysicalRoute(communicationOutput.type, device.type)) return device;
        }
        return null;
    }

    static RouteDevice chooseCommunicationOutput(List<RouteDevice> devices, int preferredId) {
        return chooseOutput(devices, true, preferredId);
    }

    static RouteDevice chooseInput(RouteDevice selectedOutput, List<RouteDevice> inputs) {
        if (selectedOutput != null) {
            for (RouteDevice input : inputs) {
                if (matchesInput(selectedOutput, input)) return input;
            }
        }
        for (RouteDevice input : inputs)
            if (input != null && input.type == Type.BUILTIN_MIC) return input;
        return inputs.isEmpty() ? null : inputs.get(0);
    }

    /** Single playback writer, single mic reader. An enabled hardware AEC can still
     * leak amplified media on watches. Bound protection to actual buffered PCM
     * and its acoustic tail so a stalled network cannot hold the mic closed. */
    static final class EchoGuard {
        static final int TAIL_MS = 180;
        private volatile long until;
        private boolean playing, armed;
        private long lastHead, lastWritten;

        // PCM is 16 frames/ms. Polling a stuck head must not extend the deadline.
        void playback(PlaybackRoute route, long head, long written, long now) {
            boolean audible = written > head && route != PlaybackRoute.EXTERNAL;
            if (audible) {
                if (!playing || head != lastHead || written != lastWritten)
                    until = now + (written - head + 15) / 16 + TAIL_MS;
            } else if (playing || armed) {
                until = now + TAIL_MS;
            }
            lastHead = head;
            lastWritten = written;
            playing = audible;
            armed = false;
        }

        long beginWrite(PlaybackRoute route, long now) {
            long previous = until;
            armed = route != PlaybackRoute.EXTERNAL;
            if (armed) until = Math.max(previous, now + TAIL_MS);
            return previous;
        }

        void cancelWrite(long previous) { until = previous; armed = false; }

        boolean protect(byte[] pcm, int length, long now) {
            if (now >= until) return false;
            java.util.Arrays.fill(pcm, 0, length, (byte)0);
            return true;
        }
    }

    static PlaybackRoute playbackRoute(List<Type> devices) {
        if (devices == null || devices.isEmpty()) return PlaybackRoute.UNKNOWN;
        boolean speaker = false, external = false, unknown = false;
        for (Type type : devices) {
            if (type == Type.BUILTIN_SPEAKER) speaker = true;
            else if (isExternal(type)) external = true;
            else unknown = true;
        }
        if (speaker && (external || unknown)) return PlaybackRoute.MIXED;
        if (speaker) return PlaybackRoute.SPEAKER;
        if (external && !unknown) return PlaybackRoute.EXTERNAL;
        return PlaybackRoute.UNKNOWN;
    }

    static PlaybackRoute playbackRoute(Type device) {
        if (device == Type.BUILTIN_SPEAKER) return PlaybackRoute.SPEAKER;
        return isExternal(device) ? PlaybackRoute.EXTERNAL : PlaybackRoute.UNKNOWN;
    }

    static boolean matchesInput(RouteDevice expected, RouteDevice actual) {
        if (expected == null || actual == null) return false;
        if (expected.id >= 0 && expected.id == actual.id) return true;
        if (!sameRouteType(expected.type, actual.type)) return false;
        return expected.address.isEmpty() || actual.address.isEmpty()
                || expected.address.equals(actual.address);
    }

    private static boolean sameRouteType(Type output, Type input) {
        if (output == input) return true;
        if ((output == Type.USB_DEVICE || output == Type.USB_HEADSET)
                && (input == Type.USB_DEVICE || input == Type.USB_HEADSET)) return true;
        return isBluetooth(output) && (input == Type.BLUETOOTH_SCO || input == Type.BLE_HEADSET);
    }

    private static boolean samePhysicalRoute(Type first, Type second) {
        if (first == second) return true;
        if (first == Type.BLUETOOTH_SCO && second == Type.BLUETOOTH_A2DP
                || first == Type.BLUETOOTH_A2DP && second == Type.BLUETOOTH_SCO) return true;
        if ((first == Type.USB_DEVICE || first == Type.USB_HEADSET)
                && (second == Type.USB_DEVICE || second == Type.USB_HEADSET)) return true;
        return (first == Type.WIRED_HEADSET || first == Type.WIRED_HEADPHONES)
                && (second == Type.WIRED_HEADSET || second == Type.WIRED_HEADPHONES);
    }

    private static boolean sameOutputProfile(Type first, Type second) {
        if (first == second) return true;
        if ((first == Type.USB_DEVICE || first == Type.USB_HEADSET)
                && (second == Type.USB_DEVICE || second == Type.USB_HEADSET)) return true;
        return (first == Type.WIRED_HEADSET || first == Type.WIRED_HEADPHONES)
                && (second == Type.WIRED_HEADSET || second == Type.WIRED_HEADPHONES);
    }

    private static boolean isBluetooth(Type type) {
        return type == Type.BLUETOOTH_SCO || type == Type.BLUETOOTH_A2DP
                || type == Type.BLE_HEADSET || type == Type.BLE_SPEAKER;
    }

    static boolean isExternal(Type type) {
        return type != Type.BUILTIN_SPEAKER && type != Type.BUILTIN_MIC && type != Type.OTHER;
    }
}
