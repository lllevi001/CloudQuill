package cn.yunjian.notes;

import android.content.Context;
import org.json.JSONObject;

final class Transport {
    static final boolean TEST = false;
    static JSONObject call(Context context, JSONObject request) throws Exception {
        return Cloud.nativeCall(context, request);
    }
}
