package io.mo.xiaoaiplug.amap;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ResolveInfo;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

import org.json.JSONObject;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 高德语音服务客户端 —— 绑定 com.autonavi.minimap 的 AmapService 并收发命令。
 *
 * ## 为什么不用 URI
 *
 * URI（`androidamap://keywordNavi`）只能「打开界面」，拿不到结构化候选。
 * 要拿到「天安门广场 / 天安门东 / 天安门西」这种列表，必须走 AIDL。
 *
 * ## 协议来源
 *
 * 从 Jovi 语音 14.8.9.15 内嵌的高德 SDK 还原（反编译确认）：
 *
 * ```
 * Service: com.autonavi.minimap / com.autonavi.data.service.AmapService
 * Action:  com.autonavi.minimap.action.voice
 * 描述符:  com.autonavi.data.service.IDataProtocol
 * transact 1 = sendCommandMessage(module, method, token, paramsJson, callback)
 * ```
 *
 * 服务 `permission=null`，且小爱进程已持有 `ACCESS_DATA_SERVICE`（normal 级），
 * 所以工具跑在小爱进程里可以直接绑定。
 */
public final class AmapVoiceClient {

    private static final String TAG = "AmapVoice";

    public static final String PKG = "com.autonavi.minimap";
    private static final String ACTION = "com.autonavi.minimap.action.voice";
    /** 模块标识，Jovi 用 "amapNavi"；服务端只做日志/路由，用我们的名字即可。 */
    private static final String MODULE = "amapNavi";

    private static final long CONNECT_TIMEOUT_MS = 5000L;
    private static final long CALL_TIMEOUT_MS = 12000L;

    private static IDataProtocol sProtocol;
    private static CountDownLatch sConnectLatch;
    private static final Object LOCK = new Object();

    private AmapVoiceClient() {}

    /** 高德手机版是否安装。 */
    public static boolean isInstalled(Context ctx) {
        try {
            ctx.getPackageManager().getPackageInfo(PKG, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 建立连接（幂等）。返回是否连上。
     */
    public static boolean connect(Context ctx) {
        synchronized (LOCK) {
            if (sProtocol != null && sProtocol.asBinder().isBinderAlive()) return true;

            final Intent intent = new Intent(ACTION);
            List<ResolveInfo> list = ctx.getPackageManager().queryIntentServices(intent, 0);
            if (list == null || list.isEmpty()) {
                Log.w(TAG, "没有找到 action.voice 服务");
                return false;
            }
            ResolveInfo target = null;
            for (ResolveInfo ri : list) {
                if (PKG.equalsIgnoreCase(ri.serviceInfo.packageName)) { target = ri; break; }
            }
            if (target == null) {
                Log.w(TAG, "服务列表里没有 " + PKG);
                return false;
            }
            intent.setComponent(new ComponentName(
                    target.serviceInfo.packageName, target.serviceInfo.name));

            sConnectLatch = new CountDownLatch(1);
            final AtomicReference<IBinder> got = new AtomicReference<>();

            ServiceConnection conn = new ServiceConnection() {
                @Override
                public void onServiceConnected(ComponentName name, IBinder binder) {
                    Log.i(TAG, "已连接 " + name.flattenToShortString());
                    got.set(binder);
                    sConnectLatch.countDown();
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {
                    Log.w(TAG, "连接断开 " + name.flattenToShortString());
                    sProtocol = null;
                }
            };

            boolean bound;
            try {
                bound = ctx.bindService(intent, conn, Context.BIND_AUTO_CREATE);
            } catch (Throwable t) {
                Log.e(TAG, "bindService 异常: " + t);
                return false;
            }
            if (!bound) {
                Log.w(TAG, "bindService 返回 false");
                return false;
            }

            try {
                if (!sConnectLatch.await(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                    Log.w(TAG, "连接超时");
                    return false;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }

            IBinder binder = got.get();
            if (binder == null) return false;
            sProtocol = IDataProtocol.Stub.asInterface(binder);
            return sProtocol != null;
        }
    }

    /**
     * 发一条命令并等结果。
     *
     * @param method 命令名，取自 DataAPI 枚举（如 searchPoiInfo / selectPoi）
     * @param params 参数 JSON
     * @return 服务端返回的 JSON；失败返回 null
     */
    public static JSONObject send(Context ctx, String method, JSONObject params) {
        if (!connect(ctx)) return null;

        final CountDownLatch done = new CountDownLatch(1);
        final AtomicReference<String> result = new AtomicReference<>();
        final AtomicReference<Integer> code = new AtomicReference<>(0);

        IResultCallBack cb = new IResultCallBack.Stub() {
            @Override
            public void onJSONResultCallBack(int c, String payload) {
                code.set(c);
                result.set(payload);
                done.countDown();
            }
        };

        int token = (int) (System.currentTimeMillis() & 0x7FFFFFFF);
        try {
            sProtocol.sendCommandMessage(MODULE, method, token, params.toString(), cb);
        } catch (RemoteException e) {
            Log.e(TAG, "sendCommandMessage 失败: " + e);
            sProtocol = null;
            return null;
        }

        try {
            if (!done.await(CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                Log.w(TAG, "命令超时: " + method);
                return null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }

        String payload = result.get();
        if (payload == null || payload.isEmpty()) return null;
        try {
            JSONObject obj = new JSONObject(payload);
            obj.put("_code", code.get());
            return obj;
        } catch (Throwable t) {
            // 返回的不是 JSON 就把原文塞进去
            JSONObject obj = new JSONObject();
            try {
                obj.put("_raw", payload);
                obj.put("_code", code.get());
            } catch (Throwable ignored) { }
            return obj;
        }
    }

    /** 断开连接。 */
    public static void disconnect() {
        synchronized (LOCK) {
            sProtocol = null;
        }
    }
}
