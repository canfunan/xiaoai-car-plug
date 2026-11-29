package io.mo.xiaoaiplug.car

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel
import android.util.Log
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 高德车机版 JSON Protocol 客户端。
 *
 * ## 为什么不用 URI
 *
 * 高德车机版（com.autonavi.amapauto）虽然 manifest 里声明了
 * `androidauto://navi`、`androidauto://route`、`androidauto://keywordNavi`
 * 这些 host，但**实测全部只拉起 MainMapActivity，不会真的算路**。
 * 用 `am start` 逐个试过，界面停在主地图，没有路线规划页。
 *
 * 真正能算路的是这个 AIDL 服务（反编译 9.5.0.600013 确认）：
 *
 * ```
 * Service: com.autonavi.amapauto.protocol.service.JsonProtocolService
 * Action:  com.autonavi.amapauto.aidl.json_protocol_service
 * Desc:    com.autonavi.amapauto.aidl.IJsonProtocolInterface
 *
 * transact 1 = h1(author, json)     发送请求
 * transact 2 = X(author, callback)  注册回调
 * transact 3 = z0(author, callback) 反注册
 * ```
 *
 * ## JSON 报文（protocolId 10076 = 算路）
 *
 * ```
 * {
 *   "protocolId": 10076,
 *   "needResponse": true,
 *   "requestAuthor": "xiaoaiplug",
 *   "data": {
 *     "EXTRA_SLAT": 39.9, "EXTRA_SLON": 116.4, "EXTRA_SNAME": "我的位置",
 *     "EXTRA_DLAT": 39.9087, "EXTRA_DLON": 116.3975, "EXTRA_DNAME": "天安门",
 *     "EXTRA_DEV": 0, "EXTRA_M": 0
 *   }
 * }
 * ```
 *
 * 字段名来自 `StandardProtocolKey` 的 `@id({"protocolId=10076,..."})` 注解，
 * 是 `EXTRA_*` 这种形式，**不是** `RouteRequestData` 里的 `dlat`/`dlon`。
 */
object AmapProtocolClient {

    private const val TAG = "AmapProtocol"

    const val PKG = "com.autonavi.amapauto"
    private const val SERVICE_ACTION = "com.autonavi.amapauto.aidl.json_protocol_service"
    private const val DESCRIPTOR = "com.autonavi.amapauto.aidl.IJsonProtocolInterface"
    private const val AUTHOR = "xiaoaiplug"

    /** 算路协议号，来自 StandardProtocolKey 注解 */
    const val PROTOCOL_ROUTE = 10076

    private const val BIND_TIMEOUT_SEC = 3L

    /**
     * 发起算路。
     *
     * @param destLat 目的地纬度
     * @param destLon 目的地经度
     * @param destName 目的地名称
     * @param startLat 起点纬度（0 表示用当前位置）
     * @param startLon 起点经度
     * @param startName 起点名称
     * @return 是否成功发出请求
     */
    fun routePlan(
        ctx: Context,
        destLat: Double,
        destLon: Double,
        destName: String,
        startLat: Double = 0.0,
        startLon: Double = 0.0,
        startName: String = "我的位置",
    ): Boolean {
        val json = buildRouteJson(destLat, destLon, destName, startLat, startLon, startName)
        return sendRequest(ctx, json)
    }

    fun buildRouteJson(
        destLat: Double,
        destLon: Double,
        destName: String,
        startLat: Double,
        startLon: Double,
        startName: String,
    ): String {
        val data = JSONObject().apply {
            put("EXTRA_DLAT", destLat)
            put("EXTRA_DLON", destLon)
            put("EXTRA_DNAME", destName)
            put("EXTRA_SLAT", startLat)
            put("EXTRA_SLON", startLon)
            put("EXTRA_SNAME", startName)
            put("EXTRA_DEV", 0)
            put("EXTRA_M", 0)
        }
        return JSONObject().apply {
            put("protocolId", PROTOCOL_ROUTE)
            put("needResponse", true)
            put("requestAuthor", AUTHOR)
            put("data", data)
        }.toString()
    }

    /**
     * 绑定服务并发请求。同步等待，最长 3 秒。
     */
    fun sendRequest(ctx: Context, json: String): Boolean {
        if (!isInstalled(ctx)) {
            Log.w(TAG, "高德车机版未安装")
            return false
        }

        val latch = CountDownLatch(1)
        val ok = java.util.concurrent.atomic.AtomicBoolean(false)

        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                try {
                    if (binder == null) {
                        Log.w(TAG, "binder 为 null")
                        return
                    }
                    val sent = transactRequest(binder, json)
                    ok.set(sent)
                    Log.i(TAG, "route request sent=$sent")
                } catch (t: Throwable) {
                    Log.e(TAG, "transact 失败: ${t.message}", t)
                } finally {
                    latch.countDown()
                    runCatching { ctx.unbindService(this) }
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                Log.w(TAG, "服务断开")
            }
        }

        val intent = Intent(SERVICE_ACTION).setPackage(PKG)
        val bound = runCatching {
            ctx.bindService(intent, conn, Context.BIND_AUTO_CREATE)
        }.getOrElse {
            Log.e(TAG, "bindService 异常: ${it.message}", it)
            false
        }

        if (!bound) {
            Log.w(TAG, "bindService 返回 false")
            return false
        }

        latch.await(BIND_TIMEOUT_SEC, TimeUnit.SECONDS)
        return ok.get()
    }

    /**
     * 手写 Parcel 调用 transact 1。
     *
     * 不用 AIDL 生成 Stub 的原因：本机 aidl 二进制是 x86 的，跑不了；
     * 而这段协议就三行 Parcel 操作，手写比引入构建期代码生成简单。
     */
    private fun transactRequest(binder: IBinder, json: String): Boolean {
        var data: Parcel? = null
        var reply: Parcel? = null
        return try {
            data = Parcel.obtain()
            reply = Parcel.obtain()
            data.writeInterfaceToken(DESCRIPTOR)
            data.writeString(AUTHOR)
            data.writeString(json)
            val ret = binder.transact(1, data, reply, 0)
            reply.readException()
            ret
        } catch (t: Throwable) {
            Log.e(TAG, "transactRequest 异常: ${t.message}", t)
            false
        } finally {
            reply?.recycle()
            data?.recycle()
        }
    }

    fun isInstalled(ctx: Context): Boolean = runCatching {
        ctx.packageManager.getPackageInfo(PKG, 0)
        true
    }.getOrDefault(false)
}
