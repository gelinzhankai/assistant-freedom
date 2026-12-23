package io.github.assistantfreedom;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;

/** Read-only cross-process configuration endpoint used by the scoped Xposed hooks. */
public final class ConfigProvider extends ContentProvider {
    public static final String AUTHORITY = "io.github.assistantfreedom.config";
    public static final Uri URI = Uri.parse("content://" + AUTHORITY);
    public static final String METHOD_GET_CONFIG = "get_config";

    @Override public boolean onCreate() { return true; }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!METHOD_GET_CONFIG.equals(method) || getContext() == null || !isAllowedCaller()) {
            return Bundle.EMPTY;
        }
        ConfigStore.Config config = ConfigStore.read(getContext());
        Bundle result = new Bundle();
        result.putString(ConfigStore.KEY_TARGET, config.targetComponent);
        result.putBoolean(ConfigStore.KEY_INTERCEPT_ENABLED, config.interceptEnabled);
        result.putBoolean(ConfigStore.KEY_BLOCK_XIAOAI_POWER, config.blockXiaoaiPower);
        return result;
    }

    private boolean isAllowedCaller() {
        int callingUid = Binder.getCallingUid();
        if (callingUid == Process.myUid() || callingUid == Process.SYSTEM_UID
                || callingUid == Process.ROOT_UID) return true;
        String[] packages = getContext().getPackageManager().getPackagesForUid(callingUid);
        if (packages == null) return false;
        for (String packageName : packages) {
            if ("com.miui.voiceassist".equals(packageName)) return true;
        }
        return false;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException("read-only"); }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { throw new UnsupportedOperationException("read-only"); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { throw new UnsupportedOperationException("read-only"); }
}
