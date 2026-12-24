package me.vidwave.app;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns VidWave Atom (GData 2) responses into model objects.
 */
public class AtomParser {
    private AtomParser() {
    }

    public static Feed parseVideoFeed(String xml) throws Exception {
        XmlNode root = XmlNode.parse(xml);
        if (root == null) throw new Exception("Empty response from VidWave.");
        if (!"feed".equals(root.name)) throw new Exception("Unexpected response from VidWave.");
        Feed feed = new Feed();
        feed.totalResults = parseInt(root.childText("totalResults"), 0);
        feed.startIndex = parseInt(root.childText("startIndex"), 1);
        List<XmlNode> entries = root.childrenNamed("entry");
        for (int i = 0; i < entries.size(); i++) {
            feed.videos.add(parseVideoNode(entries.get(i)));
        }
        return feed;
    }

    /** Parses an activity feed, taking the video out of each event entry. */
    public static Feed parseEventFeed(String xml) throws Exception {
        XmlNode root = XmlNode.parse(xml);
        if (root == null) throw new Exception("Empty response from VidWave.");
        if (!"feed".equals(root.name)) throw new Exception("Unexpected response from VidWave.");
        Feed feed = new Feed();
        feed.totalResults = parseInt(root.childText("totalResults"), 0);
        feed.startIndex = parseInt(root.childText("startIndex"), 1);
        List<XmlNode> entries = root.childrenNamed("entry");
        for (int i = 0; i < entries.size(); i++) {
            XmlNode outer = entries.get(i);
            XmlNode inner = findNestedEntry(outer);
            if (inner == null) continue;
            Video v = parseVideoNode(inner);
            String eventTitle = outer.childText("title");
            if (eventTitle == null || eventTitle.length() == 0) {
                String term = "";
                List<XmlNode> cats = outer.childrenNamed("category");
                for (int j = 0; j < cats.size(); j++) {
                    String scheme = cats.get(j).attr("scheme");
                    if (scheme != null && scheme.indexOf("userevents.cat") >= 0) {
                        term = cats.get(j).attr("term");
                    }
                }
                if (term == null) term = "";
                if (term.equals("video_favorited")) eventTitle = v.uploader + " favorited a video";
                else if (term.equals("video_rated")) eventTitle = v.uploader + " rated a video";
                else if (term.equals("video_commented")) eventTitle = v.uploader + " commented on a video";
                else eventTitle = v.uploader + " uploaded a video";
            }
            v.activityTitle = eventTitle == null ? "" : eventTitle;
            feed.videos.add(v);
        }
        return feed;
    }

    /** Finds the video entry inside an activity entry (it can sit inside a link). */
    private static XmlNode findNestedEntry(XmlNode node) {
        for (int i = 0; i < node.children.size(); i++) {
            XmlNode c = node.children.get(i);
            if ("entry".equals(c.name)) return c;
            XmlNode deeper = findNestedEntry(c);
            if (deeper != null) return deeper;
        }
        return null;
    }

    /** Parses the JSON search suggestion response from /complete/search. */
    public static List<String> parseSuggestions(String json) {
        List<String> out = new ArrayList<String>();
        if (json == null) return out;
        try {
            JSONArray root = new JSONArray(json.trim());
            JSONArray items = root.optJSONArray(1);
            if (items == null) return out;
            for (int i = 0; i < items.length(); i++) {
                JSONArray item = items.optJSONArray(i);
                if (item == null) continue;
                String text = item.optString(0, "");
                if (text.length() > 0) out.add(text);
            }
        } catch (Exception e) {
            // ignore malformed suggestion replies
        }
        return out;
    }

    public static Video parseVideo(String xml) throws Exception {
        XmlNode root = XmlNode.parse(xml);
        if (root == null) throw new Exception("Empty response from VidWave.");
        if ("entry".equals(root.name)) return parseVideoNode(root);
        if ("feed".equals(root.name)) {
            List<XmlNode> entries = root.childrenNamed("entry");
            if (!entries.isEmpty()) return parseVideoNode(entries.get(0));
        }
        throw new Exception("Video not found.");
    }

    private static Video parseVideoNode(XmlNode node) {
        Video v = new Video();
        String id = node.childText("id");
        if (id != null) {
            int idx = id.indexOf("video:");
            if (idx >= 0) v.id = id.substring(idx + 6);
        }
        v.title = node.childText("title");
        v.published = node.childText("published");
        XmlNode author = node.child("author");
        if (author != null) v.uploader = author.childText("name");

        XmlNode group = node.child("group");
        if (group != null) {
            String mediaTitle = group.childText("title");
            if (mediaTitle != null && mediaTitle.length() > 0) v.title = mediaTitle;
            String desc = group.childText("description");
            if (desc != null) v.description = desc;
            XmlNode cat = group.child("category");
            if (cat != null) {
                String label = cat.attr("label");
                v.category = (label != null && label.length() > 0) ? label : cat.text.trim();
            }
            XmlNode dur = group.child(XmlNode.YT, "duration");
            if (dur == null) dur = group.child("duration");
            if (dur != null) v.duration = parseInt(dur.attr("seconds"), 0);
            String vid = group.childText("videoid");
            if (vid != null && vid.length() > 0) v.id = vid;

            String smallThumb = null;
            String mediumThumb = null;
            String largeThumb = null;
            String anyThumb = null;
            String bestPlay = null;
            String anyPlay = null;
            String compatPlay = null;
            List<XmlNode> kids = group.children;
            for (int i = 0; i < kids.size(); i++) {
                XmlNode c = kids.get(i);
                if ("thumbnail".equals(c.name)) {
                    String url = c.attr("url");
                    if (url == null) continue;
                    if (anyThumb == null) anyThumb = url;
                    String tname = c.attr("name");
                    if ("mqdefault".equals(tname)) mediumThumb = url;
                    else if ("hqdefault".equals(tname)) largeThumb = url;
                    else if ("default".equals(tname)) smallThumb = url;
                } else if ("content".equals(c.name)) {
                    String url = c.attr("url");
                    String type = c.attr("type");
                    if (url == null || type == null || !type.startsWith("video/")) continue;
                    if (anyPlay == null) anyPlay = url;
                    String format = c.attr("format");
                    if ("18".equals(format) || "true".equals(c.attr("isDefault"))) {
                        bestPlay = url;
                    }
                    if ("1".equals(format) || "6".equals(format) || "17".equals(format)
                            || type.indexOf("3gpp") >= 0 || type.indexOf("h263") >= 0) {
                        compatPlay = url;
                    }
                }
            }
            v.thumbSmall = firstNonNull(smallThumb, anyThumb, mediumThumb, largeThumb);
            v.thumbLarge = firstNonNull(mediumThumb, largeThumb, smallThumb, anyThumb);
            v.playUrl = firstNonNull(bestPlay, anyPlay, null, null);
            v.playUrlCompat = firstNonNull(compatPlay, v.playUrl, null, null);
        }

        if (v.id == null) v.id = "";
        if (v.playUrl == null && v.id.length() > 0) {
            v.playUrl = Api.BASE + "/videoplayback/" + v.id + ".mp4";
        }
        if (v.thumbSmall == null && v.id.length() > 0) {
            v.thumbSmall = Api.BASE + "/vi/" + v.id + "/default.jpg";
        }
        if (v.thumbLarge == null && v.id.length() > 0) {
            v.thumbLarge = Api.BASE + "/vi/" + v.id + "/mqdefault.jpg";
        }

        // The feed has two <rating> elements: gd:rating (stars) and yt:rating (likes).
        XmlNode gdRating = node.child(XmlNode.GD, "rating");
        if (gdRating != null) {
            v.rating = parseDouble(gdRating.attr("average"), 0);
            v.ratingCount = parseInt(gdRating.attr("numRaters"), 0);
        }
        XmlNode stat = node.child(XmlNode.YT, "statistics");
        if (stat != null) {
            v.views = parseLong(stat.attr("viewCount"), 0);
            v.favorites = parseLong(stat.attr("favoriteCount"), 0);
        }
        XmlNode ytRating = node.child(XmlNode.YT, "rating");
        if (ytRating != null) {
            v.likes = parseLong(ytRating.attr("numLikes"), 0);
            v.dislikes = parseLong(ytRating.attr("numDislikes"), 0);
        }
        XmlNode comments = node.child(XmlNode.GD, "comments");
        if (comments != null) {
            XmlNode fl = comments.child("feedLink");
            if (fl != null) v.commentCount = parseInt(fl.attr("countHint"), 0);
        }

        if (v.title == null) v.title = "";
        if (v.uploader == null) v.uploader = "";
        if (v.description == null) v.description = "";
        return v;
    }

    public static CommentPage parseCommentFeed(String xml) throws Exception {
        XmlNode root = XmlNode.parse(xml);
        if (root == null) throw new Exception("Empty response from VidWave.");
        if (!"feed".equals(root.name)) throw new Exception("Unexpected response from VidWave.");
        CommentPage page = new CommentPage();
        page.totalResults = parseInt(root.childText("totalResults"), 0);
        page.startIndex = parseInt(root.childText("startIndex"), 1);
        List<XmlNode> entries = root.childrenNamed("entry");
        for (int i = 0; i < entries.size(); i++) {
            page.comments.add(parseCommentNode(entries.get(i)));
        }
        return page;
    }

    public static Comment parseComment(String xml) throws Exception {
        XmlNode root = XmlNode.parse(xml);
        if (root == null) throw new Exception("Empty response from VidWave.");
        if ("entry".equals(root.name)) return parseCommentNode(root);
        if ("feed".equals(root.name)) {
            List<XmlNode> entries = root.childrenNamed("entry");
            if (!entries.isEmpty()) return parseCommentNode(entries.get(0));
        }
        throw new Exception("Comment not found.");
    }

    private static Comment parseCommentNode(XmlNode node) {
        Comment c = new Comment();
        String id = node.childText("id");
        if (id != null) {
            int idx = id.lastIndexOf(':');
            c.id = idx >= 0 ? id.substring(idx + 1) : id;
        }
        XmlNode author = node.child("author");
        if (author != null) c.author = author.childText("name");
        String content = node.childText("content");
        if (content == null) content = node.childText("summary");
        c.text = content == null ? "" : content;
        c.published = node.childText("published");
        if (c.author == null) c.author = "";
        return c;
    }

    public static Channel parseChannel(String xml) throws Exception {
        XmlNode root = XmlNode.parse(xml);
        if (root == null) throw new Exception("Empty response from VidWave.");
        if ("feed".equals(root.name)) {
            List<XmlNode> entries = root.childrenNamed("entry");
            if (entries.isEmpty()) throw new Exception("Channel not found.");
            return parseChannelEntry(entries.get(0));
        }
        if (!"entry".equals(root.name)) throw new Exception("Channel not found.");
        return parseChannelEntry(root);
    }

    /** Parses a channel search feed, a subscription feed or a suggestion feed. */
    public static List<Channel> parseChannelFeed(String xml) throws Exception {
        XmlNode root = XmlNode.parse(xml);
        if (root == null) throw new Exception("Empty response from VidWave.");
        List<Channel> out = new ArrayList<Channel>();
        if ("feed".equals(root.name)) {
            List<XmlNode> entries = root.childrenNamed("entry");
            for (int i = 0; i < entries.size(); i++) {
                out.add(parseChannelEntry(entries.get(i)));
            }
        } else if ("entry".equals(root.name)) {
            out.add(parseChannelEntry(root));
        } else {
            throw new Exception("Unexpected response from VidWave.");
        }
        return out;
    }

    private static Channel parseChannelEntry(XmlNode node) {
        Channel ch = new Channel();
        String name = null;
        XmlNode cid = node.child(XmlNode.YT, "channelId");
        if (cid != null) name = cid.text.trim();
        if (name == null || name.length() == 0) name = node.childText("channelId");
        if (name == null || name.length() == 0) {
            XmlNode u = node.child(XmlNode.YT, "username");
            if (u != null) name = u.text.trim();
        }
        if (name == null || name.length() == 0) {
            String id = node.childText("id");
            if (id != null) {
                int idx = id.lastIndexOf(':');
                if (idx >= 0) name = id.substring(idx + 1);
            }
        }
        if (name == null || name.length() == 0) {
            XmlNode author = node.child("author");
            if (author != null) {
                XmlNode uid = author.child(XmlNode.YT, "userId");
                if (uid != null) name = uid.text.trim();
                if (name == null || name.length() == 0) {
                    String an = author.childText("name");
                    if (an != null) name = an;
                }
            }
        }
        if (name == null || name.length() == 0) {
            List<XmlNode> cats = node.childrenNamed("category");
            for (int i = 0; i < cats.size(); i++) {
                XmlNode cat = cats.get(i);
                String scheme = cat.attr("scheme");
                String term = cat.attr("term");
                if (term != null && term.length() > 0 && scheme != null
                        && scheme.indexOf("gdata.youtube.com/schemas/2007") >= 0) {
                    name = term;
                    break;
                }
            }
        }
        ch.name = name == null ? "" : name;
        String title = node.childText("title");
        ch.title = (title != null && title.length() > 0) ? title : ch.name;
        String summary = node.childText("summary");
        if (summary == null) summary = node.childText("content");
        ch.summary = summary == null ? "" : summary;

        XmlNode thumb = node.child("thumbnail");
        if (thumb != null) {
            String url = thumb.attr("url");
            if (url != null && url.length() > 0) ch.avatarUrl = url;
        }
        if (ch.avatarUrl == null || ch.avatarUrl.length() == 0) {
            ch.avatarUrl = Api.BASE + "/avatar/" + Api.seg(ch.name) + ".jpg";
        }
        XmlNode stat = node.child(XmlNode.YT, "channelStatistics");
        if (stat != null) {
            ch.subscribers = parseLong(stat.attr("subscriberCount"), -1);
            ch.views = parseLong(stat.attr("viewCount"), -1);
        }

        List<XmlNode> links = node.childrenNamed("feedLink");
        for (int i = 0; i < links.size(); i++) {
            XmlNode l = links.get(i);
            String rel = l.attr("rel");
            if (rel != null && (rel.endsWith("user.uploads") || rel.endsWith("channel.content"))) {
                ch.uploadsCount = parseInt(l.attr("countHint"), -1);
            }
        }
        return ch;
    }

    public static List<Playlist> parsePlaylistFeed(String xml) throws Exception {
        XmlNode root = XmlNode.parse(xml);
        if (root == null) throw new Exception("Empty response from VidWave.");
        List<Playlist> out = new ArrayList<Playlist>();
        List<XmlNode> entries;
        if ("feed".equals(root.name)) {
            entries = root.childrenNamed("entry");
        } else if ("entry".equals(root.name)) {
            entries = new ArrayList<XmlNode>();
            entries.add(root);
        } else {
            throw new Exception("Unexpected response from VidWave.");
        }
        for (int i = 0; i < entries.size(); i++) {
            XmlNode node = entries.get(i);
            Playlist p = new Playlist();
            XmlNode pid = node.child(XmlNode.YT, "playlistId");
            if (pid != null) p.id = pid.text.trim();
            if (p.id.length() == 0) {
                String id = node.childText("id");
                if (id != null) {
                    int idx = id.lastIndexOf(':');
                    if (idx >= 0) p.id = id.substring(idx + 1);
                }
            }
            String title = node.childText("title");
            p.title = title == null ? "" : title;
            String summary = node.childText("summary");
            p.summary = summary == null ? "" : summary;
            XmlNode count = node.child(XmlNode.YT, "countHint");
            if (count != null) p.count = parseInt(count.text, 0);
            if (p.count == 0) {
                List<XmlNode> links = node.childrenNamed("feedLink");
                for (int j = 0; j < links.size(); j++) {
                    String rel = links.get(j).attr("rel");
                    if (rel != null && rel.endsWith("playlist")) {
                        p.count = parseInt(links.get(j).attr("countHint"), 0);
                    }
                }
            }
            XmlNode author = node.child("author");
            if (author != null) {
                String an = author.childText("name");
                if (an != null) p.author = an;
            }
            out.add(p);
        }
        return out;
    }

    private static String firstNonNull(String a, String b, String c, String d) {
        if (a != null) return a;
        if (b != null) return b;
        if (c != null) return c;
        return d;
    }

    private static int parseInt(String s, int def) {
        if (s == null) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static long parseLong(String s, long def) {
        if (s == null) return def;
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static double parseDouble(String s, double def) {
        if (s == null) return def;
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return def;
        }
    }
}
