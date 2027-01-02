package com.tencent.qqnt.patch.util;

import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsProvider;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 私有存储文档提供器：把 QQ 的 /data/user/0/com.tencent.mobileqq（以及 user_de、Android/data、Android/obb）
 * 以 DocumentsProvider 的形式暴露给系统 SAF，供 MT 管理器等文件管理器作为「存储卷」访问。
 *
 * 注意：manifest 里 android:enabled=false，只有在「设置 → 高级 → 允许三方APP访问私有存储」打开后
 * （PackageManager.setComponentEnabledSetting 启用组件）才会被系统发现并实例化。
 * 本类只在宿主进程内运行，路径解析与权限判断完全依赖宿主自己的 UID。
 */
public class ZzzDocumentsProvider extends DocumentsProvider {

    public static final String AUTHORITY = "com.tencent.mobileqq.MTDataFilesProvider";
    public static final String DOCUMENTS_ACTION = "android.content.action.DOCUMENTS_PROVIDER";

    private static final String LABEL_DATA_DIR = "data";
    private static final String LABEL_DE_DATA_DIR = "user_de_data";
    private static final String LABEL_EX_DATA_DIR = "android_data";
    private static final String LABEL_OBB_DIR = "android_obb";

    private static final String COLUMN_MT_PATH = "mt_path";
    private static final String COLUMN_MT_EXTRAS = "mt_extras";

    private static final String[] DEFAULT_ROOT_PROJECTION = new String[]{
            DocumentsContract.Root.COLUMN_ROOT_ID,
            DocumentsContract.Root.COLUMN_MIME_TYPES,
            DocumentsContract.Root.COLUMN_FLAGS,
            DocumentsContract.Root.COLUMN_ICON,
            DocumentsContract.Root.COLUMN_TITLE,
            DocumentsContract.Root.COLUMN_SUMMARY,
            DocumentsContract.Root.COLUMN_DOCUMENT_ID,
    };

    private static final String[] DEFAULT_DOCUMENT_PROJECTION = new String[]{
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS,
            DocumentsContract.Document.COLUMN_SIZE,
            COLUMN_MT_PATH,
            COLUMN_MT_EXTRAS,
    };

    private String packageName = "";
    private File dataDir;
    private File deDataDir;
    private File exDataDir;
    private File obbDir;

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public void attachInfo(Context context, ProviderInfo info) {
        super.attachInfo(context, info);
        packageName = context.getPackageName();
        File filesDir = context.getFilesDir();
        dataDir = filesDir == null ? null : filesDir.getParentFile();
        if (dataDir != null) {
            String p = dataDir.getPath();
            if (p != null && p.startsWith("/data/user/")) {
                deDataDir = new File("/data/user_de/" + p.substring(11));
            }
        }
        File extDir = context.getExternalFilesDir(null);
        exDataDir = extDir == null ? null : extDir.getParentFile();
        try {
            obbDir = context.getObbDir();
        } catch (Throwable ignored) {
            obbDir = null;
        }
    }

    @Override
    public Cursor queryRoots(String[] projection) {
        String[] cols = projection != null ? projection : DEFAULT_ROOT_PROJECTION;
        MatrixCursor result = new MatrixCursor(cols);
        Context context = getContext();
        String appName = "";
        int icon = 0;
        try {
            appName = context.getApplicationInfo().loadLabel(context.getPackageManager()).toString();
            icon = context.getApplicationInfo().icon;
        } catch (Throwable ignored) {
        }
        MatrixCursor.RowBuilder row = result.newRow();
        add(row, cols, DocumentsContract.Root.COLUMN_ROOT_ID, packageName);
        add(row, cols, DocumentsContract.Root.COLUMN_DOCUMENT_ID, packageName);
        add(row, cols, DocumentsContract.Root.COLUMN_SUMMARY, packageName);
        add(row, cols, DocumentsContract.Root.COLUMN_FLAGS,
                DocumentsContract.Root.FLAG_SUPPORTS_CREATE
                        | DocumentsContract.Root.FLAG_LOCAL_ONLY
                        | DocumentsContract.Root.FLAG_SUPPORTS_IS_CHILD);
        add(row, cols, DocumentsContract.Root.COLUMN_TITLE, appName);
        add(row, cols, DocumentsContract.Root.COLUMN_MIME_TYPES, "*/*");
        add(row, cols, DocumentsContract.Root.COLUMN_ICON, icon);
        return result;
    }

    @Override
    public Cursor queryDocument(String documentId, String[] projection) {
        String[] cols = projection != null ? projection : DEFAULT_DOCUMENT_PROJECTION;
        MatrixCursor cursor = new MatrixCursor(cols);
        appendFileInfo(cursor, cols, documentId, null);
        return cursor;
    }

    @Override
    public Cursor queryChildDocuments(String parentDocumentId, String[] projection, String sortOrder) {
        String[] cols = projection != null ? projection : DEFAULT_DOCUMENT_PROJECTION;
        MatrixCursor cursor = new MatrixCursor(cols);
        File file = null;
        try {
            file = retrieveFile(parentDocumentId, true);
        } catch (FileNotFoundException ignored) {
            file = null;
        }
        if (file == null) {
            if (dataDir != null && dataDir.isDirectory()) {
                appendFileInfo(cursor, cols, childDocId(parentDocumentId, LABEL_DATA_DIR), dataDir);
            }
            if (deDataDir != null && deDataDir.isDirectory()) {
                appendFileInfo(cursor, cols, childDocId(parentDocumentId, LABEL_DE_DATA_DIR), deDataDir);
            }
            if (exDataDir != null && exDataDir.isDirectory()) {
                appendFileInfo(cursor, cols, childDocId(parentDocumentId, LABEL_EX_DATA_DIR), exDataDir);
            }
            if (obbDir != null && obbDir.isDirectory()) {
                appendFileInfo(cursor, cols, childDocId(parentDocumentId, LABEL_OBB_DIR), obbDir);
            }
        } else {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    appendFileInfo(cursor, cols, childDocId(parentDocumentId, child.getName()), child);
                }
            }
        }
        return cursor;
    }

    @Override
    public ParcelFileDescriptor openDocument(String documentId, String mode, CancellationSignal signal)
            throws FileNotFoundException {
        File file = retrieveFile(documentId, false);
        if (file == null) {
            throw new FileNotFoundException(documentId + " not found");
        }
        int fileMode;
        try {
            fileMode = ParcelFileDescriptor.parseMode(mode);
        } catch (Throwable t) {
            throw new FileNotFoundException("bad mode: " + mode);
        }
        return ParcelFileDescriptor.open(file, fileMode);
    }

    @Override
    public boolean isChildDocument(String parentDocumentId, String documentId) {
        return parentDocumentId != null && documentId != null && documentId.startsWith(parentDocumentId);
    }

    @Override
    public String createDocument(String parentDocumentId, String mimeType, String displayName)
            throws FileNotFoundException {
        File dir = retrieveFile(parentDocumentId, true);
        if (dir != null) {
            File file = new File(dir, displayName);
            int i = 2;
            while (file.exists()) {
                file = new File(dir, displayName + " (" + (i++) + ")");
            }
            try {
                boolean ok = DocumentsContract.Document.MIME_TYPE_DIR.equals(mimeType)
                        ? file.mkdirs()
                        : file.createNewFile();
                if (ok) {
                    return childDocId(parentDocumentId, file.getName());
                }
            } catch (Throwable ignored) {
            }
        }
        throw new FileNotFoundException("Failed to create document in " + parentDocumentId + " with name " + displayName);
    }

    @Override
    public void removeDocument(String documentId, String parentDocumentId) throws FileNotFoundException {
        deleteDocument(documentId);
    }

    @Override
    public void deleteDocument(String documentId) throws FileNotFoundException {
        File file = retrieveFile(documentId, true);
        if (file == null || !deleteRecursively(file)) {
            throw new FileNotFoundException("Failed to delete document " + documentId);
        }
    }

    @Override
    public String moveDocument(String sourceDocumentId, String sourceParentDocumentId,
                               String targetParentDocumentId) throws FileNotFoundException {
        File sourceFile = retrieveFile(sourceDocumentId, true);
        File targetDir = retrieveFile(targetParentDocumentId, true);
        if (sourceFile != null && targetDir != null) {
            File targetFile = new File(targetDir, sourceFile.getName());
            if (!targetFile.exists() && sourceFile.renameTo(targetFile)) {
                return childDocId(targetParentDocumentId, targetFile.getName());
            }
        }
        throw new FileNotFoundException("Failed move document " + sourceDocumentId + " to " + targetParentDocumentId);
    }

    @Override
    public String renameDocument(String documentId, String displayName) throws FileNotFoundException {
        File file = retrieveFile(documentId, true);
        File parent = file == null ? null : file.getParentFile();
        if (file == null || parent == null || !file.renameTo(new File(parent, displayName))) {
            throw new FileNotFoundException("Failed to rename document " + documentId + " with name " + displayName);
        }
        int idx = documentId == null ? -1 : documentId.lastIndexOf('/');
        String parentDocId = idx >= 0 ? documentId.substring(0, idx) : documentId;
        return childDocId(parentDocId, displayName);
    }

    @Override
    public String getDocumentType(String documentId) throws FileNotFoundException {
        File file = retrieveFile(documentId, true);
        if (file == null) {
            throw new FileNotFoundException(documentId + " not found");
        }
        return mimeTypeOf(file);
    }

    /**
     * MT 管理器的私有扩展方法（mt: 前缀），比标准 SAF 多出 chmod / 建符号链接 / 改 mtime。
     */
    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Bundle superResult = super.call(method, arg, extras);
        if (superResult != null || method == null || !method.startsWith("mt:") || extras == null) {
            return superResult;
        }
        String documentId = null;
        try {
            Uri uri = extras.getParcelable("uri");
            if (uri != null) {
                documentId = DocumentsContract.getDocumentId(uri);
            }
        } catch (Throwable ignored) {
        }
        if (documentId == null) {
            Bundle b = new Bundle();
            b.putBoolean("result", false);
            b.putString("message", "not found documentId");
            return b;
        }
        try {
            if ("mt:setPermissions".equals(method)) {
                File file = retrieveFile(documentId, true);
                if (file == null) {
                    return failBundle(null);
                }
                Os.chmod(file.getPath(), extras.getInt("permissions"));
                return okBundle();
            }
            if ("mt:createSymlink".equals(method)) {
                File file = retrieveFile(documentId, false);
                if (file == null) {
                    return failBundle(null);
                }
                Os.symlink(extras.getString("path"), file.getPath());
                return okBundle();
            }
            if ("mt:setLastModified".equals(method)) {
                File file = retrieveFile(documentId, true);
                if (file == null) {
                    return failBundle(null);
                }
                Bundle b = new Bundle();
                b.putBoolean("result", file.setLastModified(extras.getLong("time")));
                return b;
            }
            return failBundle("Unsupported method: " + method);
        } catch (Throwable t) {
            return failBundle(String.valueOf(t.getMessage()));
        }
    }

    private static Bundle okBundle() {
        Bundle b = new Bundle();
        b.putBoolean("result", true);
        return b;
    }

    private static Bundle failBundle(String message) {
        Bundle b = new Bundle();
        b.putBoolean("result", false);
        if (message != null) {
            b.putString("message", message);
        }
        return b;
    }

    private File retrieveFile(String documentId, boolean check) throws FileNotFoundException {
        if (documentId == null || packageName == null || !documentId.startsWith(packageName)) {
            throw new FileNotFoundException(documentId + " not found");
        }
        String path = documentId.substring(packageName.length());
        if (path.startsWith("/")) {
            path = path.substring(1);
        }
        if (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if (path.isEmpty()) {
            return null;
        }
        int slash = path.indexOf('/');
        String rootLabel = slash < 0 ? path : path.substring(0, slash);
        String childPath = slash < 0 ? "" : path.substring(slash + 1);
        File base;
        if (LABEL_DATA_DIR.equalsIgnoreCase(rootLabel)) {
            base = dataDir;
        } else if (LABEL_DE_DATA_DIR.equalsIgnoreCase(rootLabel)) {
            base = deDataDir;
        } else if (LABEL_EX_DATA_DIR.equalsIgnoreCase(rootLabel)) {
            base = exDataDir;
        } else if (LABEL_OBB_DIR.equalsIgnoreCase(rootLabel)) {
            base = obbDir;
        } else {
            throw new FileNotFoundException(documentId + " not found");
        }
        if (base == null) {
            throw new FileNotFoundException(documentId + " not found");
        }
        File file = childPath.isEmpty() ? base : new File(base, childPath);
        if (check) {
            try {
                Os.lstat(file.getPath());
            } catch (Throwable t) {
                throw new FileNotFoundException(documentId + " not found");
            }
        }
        return file;
    }

    private void appendFileInfo(MatrixCursor cursor, String[] cols, String documentId, File file) {
        File finalFile = file;
        if (finalFile == null) {
            try {
                finalFile = retrieveFile(documentId, true);
            } catch (FileNotFoundException e) {
                finalFile = null;
            }
        }
        if (finalFile == null) {
            MatrixCursor.RowBuilder row = cursor.newRow();
            add(row, cols, DocumentsContract.Document.COLUMN_DOCUMENT_ID, packageName);
            add(row, cols, DocumentsContract.Document.COLUMN_DISPLAY_NAME, packageName);
            add(row, cols, DocumentsContract.Document.COLUMN_SIZE, 0L);
            add(row, cols, DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.MIME_TYPE_DIR);
            add(row, cols, DocumentsContract.Document.COLUMN_LAST_MODIFIED, 0L);
            add(row, cols, DocumentsContract.Document.COLUMN_FLAGS, 0);
            return;
        }

        int flags = 0;
        if (finalFile.isDirectory() && finalFile.canWrite()) {
            flags = DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE;
        } else if (finalFile.isFile() && finalFile.canWrite()) {
            flags = DocumentsContract.Document.FLAG_SUPPORTS_WRITE;
        }
        File parent = finalFile.getParentFile();
        if (parent != null && parent.canWrite()) {
            flags |= DocumentsContract.Document.FLAG_SUPPORTS_DELETE
                    | DocumentsContract.Document.FLAG_SUPPORTS_RENAME
                    | DocumentsContract.Document.FLAG_SUPPORTS_REMOVE
                    | DocumentsContract.Document.FLAG_SUPPORTS_MOVE;
        }

        String path = finalFile.getPath();
        boolean extraInfo = false;
        String name;
        if (dataDir != null && path.equals(dataDir.getPath())) {
            name = LABEL_DATA_DIR;
        } else if (deDataDir != null && path.equals(deDataDir.getPath())) {
            name = LABEL_DE_DATA_DIR;
        } else if (exDataDir != null && path.equals(exDataDir.getPath())) {
            name = LABEL_EX_DATA_DIR;
        } else if (obbDir != null && path.equals(obbDir.getPath())) {
            name = LABEL_OBB_DIR;
        } else {
            extraInfo = true;
            name = finalFile.getName();
        }

        MatrixCursor.RowBuilder row = cursor.newRow();
        add(row, cols, DocumentsContract.Document.COLUMN_DOCUMENT_ID, documentId);
        add(row, cols, DocumentsContract.Document.COLUMN_DISPLAY_NAME, name);
        add(row, cols, DocumentsContract.Document.COLUMN_SIZE, finalFile.length());
        add(row, cols, DocumentsContract.Document.COLUMN_MIME_TYPE, mimeTypeOf(finalFile));
        add(row, cols, DocumentsContract.Document.COLUMN_LAST_MODIFIED, finalFile.lastModified());
        add(row, cols, DocumentsContract.Document.COLUMN_FLAGS, flags);
        add(row, cols, COLUMN_MT_PATH, finalFile.getAbsolutePath());

        if (extraInfo) {
            try {
                StructStat st = Os.lstat(path);
                StringBuilder sb = new StringBuilder();
                sb.append(st.st_mode).append('|').append(st.st_uid).append('|').append(st.st_gid);
                if (OsConstants.S_ISLNK(st.st_mode)) {
                    sb.append('|').append(Os.readlink(path));
                }
                add(row, cols, COLUMN_MT_EXTRAS, sb.toString());
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean deleteRecursively(File f) {
        if (f == null) {
            return false;
        }
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) {
                    deleteRecursively(c);
                }
            }
        }
        return f.delete();
    }

    private static void add(MatrixCursor.RowBuilder row, String[] cols, String column, Object value) {
        if (cols == null) {
            return;
        }
        for (String c : cols) {
            if (column.equals(c)) {
                row.add(column, value);
                return;
            }
        }
    }

    private static String childDocId(String parent, String name) {
        if (parent == null) {
            return name;
        }
        return parent.endsWith("/") ? parent + name : parent + "/" + name;
    }

    private static String mimeTypeOf(File file) {
        if (file.isDirectory()) {
            return DocumentsContract.Document.MIME_TYPE_DIR;
        }
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot < name.length() - 1) {
            String ext = name.substring(dot + 1);
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mime != null && !mime.isEmpty()) {
                return mime;
            }
        }
        return "application/octet-stream";
    }
}
