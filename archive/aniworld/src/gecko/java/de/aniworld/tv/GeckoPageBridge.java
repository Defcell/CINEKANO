package de.aniworld.tv;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.WebExtension;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Allows TV input commands to reach the bundled navigation script in a Gecko document. */
final class GeckoPageBridge implements WebExtension.MessageDelegate, WebExtension.PortDelegate {
    private static final String ADDON_ID = "tv-navigation@aniworld.local";
    private static final String LOCATION = "resource://android/assets/tv-navigation-bridge/";
    private static final String NATIVE_APP = "tv-navigation";
    private static final long RESPONSE_TIMEOUT_MS = 850;

    interface Callback {
        void onResult(Object value);
    }

    interface LanguageListener {
        void onLanguage(String language);
    }

    private final GeckoSession session;
    private final WebExtension addon;
    private final LanguageListener languageListener;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final Map<Integer, Pending> pending = new HashMap<>();
    private WebExtension.Port currentPort;
    private int nextId;
    private boolean closed;

    static GeckoResult<WebExtension> install(GeckoRuntime runtime) {
        return runtime.getWebExtensionController().ensureBuiltIn(LOCATION, ADDON_ID);
    }

    GeckoPageBridge(GeckoSession session, WebExtension addon, LanguageListener languageListener) {
        this.session = session;
        this.addon = addon;
        this.languageListener = languageListener;
        session.getWebExtensionController().setMessageDelegate(addon, this, NATIVE_APP);
    }

    void call(String action, String argument, Callback callback) {
        if (closed || currentPort == null || !allowedAction(action, argument)) {
            if (callback != null) {
                callback.onResult(null);
            }
            return;
        }
        JSONObject command = new JSONObject();
        int id = callback == null ? 0 : ++nextId;
        try {
            command.put("id", id);
            command.put("action", action);
            if (argument != null) {
                command.put("argument", argument);
            }
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
        if (callback != null) {
            Runnable timeout = () -> complete(id, null);
            pending.put(id, new Pending(action, callback, timeout));
            timer.postDelayed(timeout, RESPONSE_TIMEOUT_MS);
        }
        currentPort.postMessage(command);
    }

    void requestLanguage() {
        WebExtension.Port port = currentPort;
        if (languageListener == null || port == null || !isAniWorldPage(port.sender.url)) return;
        call("language", null, value -> {
            if (port == currentPort && ("de".equals(value) || "en".equals(value))) {
                languageListener.onLanguage((String) value);
            }
        });
    }

    @Override
    public void onConnect(WebExtension.Port port) {
        if (closed || !NATIVE_APP.equals(port.name) || port.sender.session != session
                || !ADDON_ID.equals(port.sender.webExtension.id) || !port.sender.isTopLevel()
                || port.sender.environmentType != WebExtension.MessageSender.ENV_TYPE_CONTENT_SCRIPT
                || !isWebPage(port.sender.url)) {
            port.disconnect();
            return;
        }
        WebExtension.Port previous = currentPort;
        currentPort = port;
        port.setDelegate(this);
        if (previous != null) {
            previous.disconnect();
            finishPending(true);
        }
        timer.postDelayed(() -> { if (!closed && port == currentPort) requestLanguage(); }, 250);
    }

    @Override
    public void onPortMessage(Object message, WebExtension.Port port) {
        if (port != currentPort || !(message instanceof JSONObject)) {
            return;
        }
        JSONObject reply = (JSONObject) message;
        if ("language".equals(reply.optString("type"))) {
            Uri sender = Uri.parse(port.sender.url);
            String host = sender.getHost();
            String language = reply.optString("language");
            if (languageListener != null && "https".equalsIgnoreCase(sender.getScheme())
                    && ("aniworld.to".equalsIgnoreCase(host) || "www.aniworld.to".equalsIgnoreCase(host))
                    && ("de".equals(language) || "en".equals(language))) {
                languageListener.onLanguage(language);
            }
            return;
        }
        int id = reply.optInt("id", 0);
        Pending request = pending.get(id);
        if (request != null) {
            Object value = reply.opt("value");
            boolean matchingType = "language".equals(request.action) ? value instanceof String
                    : "selectionPoint".equals(request.action)
                    ? value instanceof JSONObject : value instanceof Boolean;
            complete(id, matchingType ? value : null);
        }
    }

    @Override
    public void onDisconnect(WebExtension.Port port) {
        if (port == currentPort) {
            currentPort = null;
            finishPending(true);
        }
    }

    void close() {
        closed = true;
        session.getWebExtensionController().setMessageDelegate(addon, null, NATIVE_APP);
        if (currentPort != null) {
            currentPort.disconnect();
            currentPort = null;
        }
        finishPending(false);
    }

    private void complete(int id, Object value) {
        Pending request = pending.remove(id);
        if (request != null) {
            timer.removeCallbacks(request.timeout);
            request.callback.onResult(value);
        }
    }

    private void finishPending(boolean report) {
        List<Pending> interrupted = new ArrayList<>(pending.values());
        pending.clear();
        for (Pending request : interrupted) {
            timer.removeCallbacks(request.timeout);
            if (report) {
                request.callback.onResult(null);
            }
        }
    }

    private static boolean isWebPage(String url) {
        if (url == null) {
            return false;
        }
        String scheme = Uri.parse(url).getScheme();
        return "https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme);
    }

    private static boolean isAniWorldPage(String url) {
        if (url == null) return false;
        Uri uri = Uri.parse(url);
        return "https".equalsIgnoreCase(uri.getScheme())
                && ("aniworld.to".equalsIgnoreCase(uri.getHost())
                || "www.aniworld.to".equalsIgnoreCase(uri.getHost()));
    }

    private static boolean allowedAction(String action, String argument) {
        switch (action) {
            case "media":
                return "play".equals(argument) || "pause".equals(argument) || "toggle".equals(argument)
                        || "backward".equals(argument) || "forward".equals(argument) || "pauseAll".equals(argument);
            case "navigate":
                return "up".equals(argument) || "down".equals(argument)
                        || "left".equals(argument) || "right".equals(argument);
            case "selectionPoint":
            case "language":
            case "activate":
            case "isEditing":
            case "dismiss":
            case "clearFocus":
                return argument == null;
            default:
                return false;
        }
    }

    private static final class Pending {
        final String action;
        final Callback callback;
        final Runnable timeout;

        Pending(String action, Callback callback, Runnable timeout) {
            this.action = action;
            this.callback = callback;
            this.timeout = timeout;
        }
    }
}
