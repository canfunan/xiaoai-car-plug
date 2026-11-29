package io.mo.xiaoaiplug.amap;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

/**
 * 主动消息回调 —— 导航状态变化时服务端主动推。
 *
 * 方法签名：onMessageCallback(String) —— 只有一个 String，不是 (int, String)。
 */
public interface IMessageCallback extends IInterface {

    String DESCRIPTOR = "com.autonavi.data.service.IMessageCallback";

    void onMessageCallback(String json) throws RemoteException;

    abstract class Stub extends Binder implements IMessageCallback {

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        public static IMessageCallback asInterface(IBinder binder) {
            if (binder == null) return null;
            IInterface local = binder.queryLocalInterface(DESCRIPTOR);
            if (local instanceof IMessageCallback) return (IMessageCallback) local;
            return null;
        }

        @Override
        public IBinder asBinder() { return this; }

        @Override
        public boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                reply.writeString(DESCRIPTOR);
                return true;
            }
            if (code == 1) {
                data.enforceInterface(DESCRIPTOR);
                // 只有一个 String 参数（从 Jovi SDK 的 IMessageCallback 确认）
                String json = data.readString();
                onMessageCallback(json);
                if (reply != null) reply.writeNoException();
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    }
}
