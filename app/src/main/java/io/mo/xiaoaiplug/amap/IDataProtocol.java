package io.mo.xiaoaiplug.amap;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

/**
 * 高德语音数据协议 —— 从 Jovi 语音 14.8.9.15 内嵌的 SDK 还原。
 *
 * 描述符和 transact 码经反编译确认：
 *   transact 1 = sendCommandMessage(module, method, token, paramsJson, callback)
 *   transact 2 = setProtocolMessageCallback(callback)
 *
 * 参数语义（从 connector/a.java 的调用处确认，不是按名字猜的）：
 *   arg1 module     —— 模块标识，如 "amapNavi"
 *   arg2 method     —— 命令名，取自 DataAPI 枚举，如 "searchPoiInfo"
 *   arg3 token      —— int 请求令牌，服务端回调用同一个
 *   arg4 paramsJson —— 参数 JSON 串
 *   arg5 callback   —— 结果回调
 *
 * 服务端：com.autonavi.minimap / com.autonavi.data.service.AmapService
 * Action：com.autonavi.minimap.action.voice
 */
public interface IDataProtocol extends IInterface {

    String DESCRIPTOR = "com.autonavi.data.service.IDataProtocol";

    void sendCommandMessage(String module, String method, int token,
                            String paramsJson, IResultCallBack callback) throws RemoteException;

    void setProtocolMessageCallback(IMessageCallback callback) throws RemoteException;

    abstract class Stub extends Binder implements IDataProtocol {

        public static IDataProtocol asInterface(IBinder binder) {
            if (binder == null) return null;
            IInterface local = binder.queryLocalInterface(DESCRIPTOR);
            if (local instanceof IDataProtocol) return (IDataProtocol) local;
            return new Proxy(binder);
        }

        @Override
        public IBinder asBinder() { return this; }

        static class Proxy implements IDataProtocol {
            private final IBinder remote;

            Proxy(IBinder remote) { this.remote = remote; }

            @Override
            public IBinder asBinder() { return remote; }

            @Override
            public void sendCommandMessage(String module, String method, int token,
                                           String paramsJson, IResultCallBack callback)
                    throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeString(module);
                    data.writeString(method);
                    data.writeInt(token);
                    data.writeString(paramsJson);
                    // 和 Jovi 的写法完全一致：writeStrongBinder(asBinder())
                    // writeStrongInterface 在 Parcel 层等价，但照抄能排除变量
                    data.writeStrongBinder(callback == null ? null : callback.asBinder());
                    remote.transact(1, data, reply, 0);
                    reply.readException();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public void setProtocolMessageCallback(IMessageCallback callback)
                    throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeStrongBinder(callback == null ? null : callback.asBinder());
                    remote.transact(2, data, reply, 0);
                    reply.readException();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }
        }
    }
}
