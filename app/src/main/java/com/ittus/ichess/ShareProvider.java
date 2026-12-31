package com.ittus.ichess;

import java.io.File;
import java.io.FileNotFoundException;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

/** Serves shared images from the app's cache to other apps (read-only). */
public class ShareProvider extends ContentProvider {

	/** Authority is "<applicationId>.share" (see AndroidManifest). */
	static String authority(android.content.Context c) { return c.getPackageName() + ".share"; }

	@Override public boolean onCreate() { return true; }

	private File file(Uri uri) throws FileNotFoundException {
		String name = uri.getLastPathSegment();
		if (name == null || name.contains("/") || name.contains("..")) throw new FileNotFoundException();
		File f = new File(new File(getContext().getCacheDir(), "shared"), name);
		if (!f.exists()) throw new FileNotFoundException();
		return f;
	}

	@Override
	public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
		return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
	}

	@Override
	public Cursor query(Uri uri, String[] projection, String sel, String[] args, String sort) {
		MatrixCursor c = new MatrixCursor(new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE });
		try { c.addRow(new Object[] { uri.getLastPathSegment(), file(uri).length() }); } catch (FileNotFoundException ignored) { }
		return c;
	}

	@Override public String getType(Uri uri) { return "image/png"; }
	@Override public Uri insert(Uri uri, ContentValues v) { return null; }
	@Override public int delete(Uri uri, String s, String[] a) { return 0; }
	@Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
