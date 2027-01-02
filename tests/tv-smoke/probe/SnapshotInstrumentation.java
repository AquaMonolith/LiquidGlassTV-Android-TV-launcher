package com.liquidglasstv.smokeprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.Xml;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.StringWriter;
import org.xmlpull.v1.XmlSerializer;

/** Fresh active-window snapshot without UiAutomator's 1s idle wait. Test APK only. */
public final class SnapshotInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    private static String text(CharSequence value) {
        return value == null ? "" : value.toString();
    }

    private static void writeNode(XmlSerializer out, AccessibilityNodeInfo node, int index, int depth)
            throws java.io.IOException {
        if (depth > 64 || !node.isVisibleToUser()) return;
        out.startTag(null, "node");
        out.attribute(null, "index", Integer.toString(index));
        out.attribute(null, "resource-id", text(node.getViewIdResourceName()));
        out.attribute(null, "class", text(node.getClassName()));
        out.attribute(null, "package", text(node.getPackageName()));
        out.attribute(null, "text", text(node.getText()));
        out.attribute(null, "content-desc", text(node.getContentDescription()));
        out.attribute(null, "focusable", Boolean.toString(node.isFocusable()));
        out.attribute(null, "focused", Boolean.toString(node.isFocused()));
        out.attribute(null, "clickable", Boolean.toString(node.isClickable()));
        out.attribute(null, "enabled", Boolean.toString(node.isEnabled()));
        out.attribute(null, "scrollable", Boolean.toString(node.isScrollable()));
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        out.attribute(null, "bounds", "[" + bounds.left + "," + bounds.top + "]["
                + bounds.right + "," + bounds.bottom + "]");
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                try { writeNode(out, child, i, depth + 1); }
                finally { child.recycle(); }
            }
        }
        out.endTag(null, "node");
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            // Do not call waitForIdle: live elapsed time may update every second,
            // making the standard uiautomator dump time out on Android TV 14.
            UiAutomation automation = getUiAutomation();
            android.accessibilityservice.AccessibilityServiceInfo info = automation.getServiceInfo();
            info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                    | android.accessibilityservice.AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
            automation.setServiceInfo(info);
            // Each instrumentation starts in its own separate, short-lived process.
            AccessibilityNodeInfo root = automation.getRootInActiveWindow();
            if (root == null) throw new IllegalStateException("No active accessibility root");
            StringWriter buffer = new StringWriter();
            XmlSerializer out = Xml.newSerializer();
            out.setOutput(buffer);
            out.startTag(null, "hierarchy");
            try { writeNode(out, root, 0, 0); }
            finally { root.recycle(); }
            out.endTag(null, "hierarchy");
            out.flush();
            result.putString("tree", buffer.toString());
            finish(Activity.RESULT_OK, result);
        } catch (Exception failure) {
            result.putString("probe_error", failure.getClass().getSimpleName());
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
