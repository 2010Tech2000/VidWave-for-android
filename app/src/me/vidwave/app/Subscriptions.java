package me.vidwave.app;

import java.util.ArrayList;
import java.util.List;

/** Helpers for the signed-in user's channel subscriptions. */
public class Subscriptions {
    /** The channel of the app author, shown at the bottom of the side panel. */
    public static final String CREATOR = "2010Tech";

    private Subscriptions() {
    }

    /** Reads the names of all subscribed channels. Needs the token. Blocking. */
    public static List<String> loadNames() throws ApiException {
        String path = Api.url("/feeds/api/users/default/subscriptions",
                "start-index", "1", "max-results", "50", "v", "2");
        List<String> out = new ArrayList<String>();
        try {
            List<Channel> channels = AtomParser.parseChannelFeed(Api.get(path));
            for (int i = 0; i < channels.size(); i++) {
                Channel ch = channels.get(i);
                if (ch.name.length() > 0) out.add(ch.name);
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(-1, "Could not read your subscriptions.");
        }
        return out;
    }

    public static boolean contains(List<String> names, String name) {
        if (names == null || name == null) return false;
        for (int i = 0; i < names.size(); i++) {
            if (name.equalsIgnoreCase(names.get(i))) return true;
        }
        return false;
    }

    /** Subscribes to a channel. Needs the token. Blocking. */
    public static void subscribe(String name) throws ApiException {
        String xml = "<entry xmlns=\"" + XmlNode.ATOM + "\" xmlns:yt=\"" + XmlNode.YT
                + "\"><yt:username>" + Util.esc(name) + "</yt:username></entry>";
        Api.post("/feeds/api/users/default/subscriptions", xml);
    }

    /** Unsubscribes from a channel. Needs the token. Blocking. */
    public static void unsubscribe(String name) throws ApiException {
        Api.delete("/feeds/api/users/default/subscriptions/" + Api.seg(name));
    }
}
