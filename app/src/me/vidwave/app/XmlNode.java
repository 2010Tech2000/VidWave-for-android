package me.vidwave.app;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Stack;

/**
 * Small tree built from an XML string with the platform pull parser.
 */
public class XmlNode {
    public static final String ATOM = "http://www.w3.org/2005/Atom";
    public static final String MEDIA = "http://search.yahoo.com/mrss/";
    public static final String YT = "http://gdata.youtube.com/schemas/2007";
    public static final String GD = "http://schemas.google.com/g/2005";
    public static final String OS = "http://a9.com/-/spec/opensearch/1.1/";

    public String name;
    public String ns;
    public final Map<String, String> attrs = new HashMap<String, String>();
    public String text = "";
    public final List<XmlNode> children = new ArrayList<XmlNode>();

    public static XmlNode parse(String xml) throws Exception {
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
        p.setInput(new StringReader(xml));
        int ev = p.getEventType();
        XmlNode root = null;
        Stack<XmlNode> stack = new Stack<XmlNode>();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                XmlNode n = new XmlNode();
                n.name = p.getName();
                n.ns = p.getNamespace();
                int count = p.getAttributeCount();
                for (int i = 0; i < count; i++) {
                    n.attrs.put(p.getAttributeName(i), p.getAttributeValue(i));
                }
                if (!stack.isEmpty()) stack.peek().children.add(n);
                else root = n;
                stack.push(n);
            } else if (ev == XmlPullParser.END_TAG) {
                if (!stack.isEmpty()) stack.pop();
            } else if (ev == XmlPullParser.TEXT || ev == XmlPullParser.CDSECT) {
                if (!stack.isEmpty()) {
                    XmlNode cur = stack.peek();
                    String t = p.getText();
                    if (t != null) cur.text = cur.text + t;
                }
            }
            ev = p.next();
        }
        return root;
    }

    public XmlNode child(String childName) {
        for (int i = 0; i < children.size(); i++) {
            XmlNode c = children.get(i);
            if (c.name.equals(childName)) return c;
        }
        return null;
    }

    public XmlNode child(String childNs, String childName) {
        for (int i = 0; i < children.size(); i++) {
            XmlNode c = children.get(i);
            if (c.name.equals(childName) && childNs.equals(c.ns)) return c;
        }
        return null;
    }

    public List<XmlNode> childrenNamed(String childName) {
        List<XmlNode> out = new ArrayList<XmlNode>();
        for (int i = 0; i < children.size(); i++) {
            XmlNode c = children.get(i);
            if (c.name.equals(childName)) out.add(c);
        }
        return out;
    }

    public String childText(String childName) {
        XmlNode c = child(childName);
        return c == null ? null : c.text.trim();
    }

    public String attr(String attrName) {
        return attrs.get(attrName);
    }
}
