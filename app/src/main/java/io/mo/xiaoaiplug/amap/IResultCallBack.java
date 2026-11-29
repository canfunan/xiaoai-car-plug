package io.mo.xiaoaiplug.amap;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

/**
 * 命令执行结果回调。
 *
 * 服务端在 transact 完成后回调 `onJSONResultCallBack(code, json)`。
 *
 * 方法名必须严格一致 —— AIDL 靠 Binder 按名字反射调用，名字不对就静默丢弃。
 */
public interface IResultCallBack extends IInterface {

    String DESCRIPTOR = "com.autonavi.data.service.IResultCallBack";

    void onJSONResultCallBack(int code, String json) throws RemoteException;

    abstract class Stub extends Binder implements IResultCallBack {

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        public static IResultCallBack asInterface(IBinder binder) {
            if (binder == null) return null;
            IInterface local = binder.queryLocalInterface(DESCRIPTOR);
            if (local instanceof IResultCallBack) return (IResultCallBack) local;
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
                onJSONResultCallBack(c, json);
                if (reply != null) reply.writeNoException();
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    }
}
