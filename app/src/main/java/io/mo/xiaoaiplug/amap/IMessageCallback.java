package io.mo.xiaoaiplug.amap;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

/**
 * 主动消息回调 —— 导航状态变化时服务端主动推。
 *
 * 结构同 IResultCallBack，只是方法名不同（onMessage）。
 */
public interface IMessageCallback extends IInterface {

    String DESCRIPTOR = "com.autonavi.data.service.IMessageCallback";

    void onMessage(int code, String json) throws RemoteException;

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
                int c = data.readInt();
                String json = data.readString();
                onMessage(c, json);
                if (reply != null) reply.writeNoException();
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    }
}
