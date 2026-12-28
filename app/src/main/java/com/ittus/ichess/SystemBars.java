package com.ittus.ichess;

import android.app.Activity;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/**
 * Apps targeting Android 16 always draw edge-to-edge (behind the status and
 * navigation bars). This pads each screen's content clear of the system bars
 * and camera cutouts. On older Android versions the system already did this,
 * so the padding stays 0.
 */
final class SystemBars {

	private SystemBars() { }

	static void apply(Activity a) {
		final View content = a.findViewById(android.R.id.content);
		if (content == null) return;
		content.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
			@Override
			public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
				if (Build.VERSION.SDK_INT >= 30) {
					android.graphics.Insets b = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
					v.setPadding(b.left, b.top, b.right, b.bottom);
					return WindowInsets.CONSUMED;
				}
				v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
						insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
				return insets.consumeSystemWindowInsets();
			}
		});
		content.requestApplyInsets();
	}
}
