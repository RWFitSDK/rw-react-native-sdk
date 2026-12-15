package com.rwfitble;

import com.alibaba.fastjson.JSONObject;
import com.example.blesdk.bean.sync.MuslimCountItemBean;
import com.example.blesdk.blering.DevicePushType;
import com.example.blesdk.blering.HealthDataType;
import com.example.blesdk.blering.PushData;
import com.example.blesdk.callback.data.HealthMeasurementCallback;
import com.example.blesdk.callback.data.HealthMeasurementResult;
import com.example.blesdk.callback.data.HealthRealtimeValue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;

/** One controlOpen session at a time. RN commands and SDK callbacks can arrive on different threads. */
final class RealtimeMeasurements {
    interface Control {
        void send(int state, int code, HealthMeasurementCallback callback);
    }

    // RealtimeMetric string, SDK data type and RN HealthType are distinct identifiers.
    private enum Metric {
        HR("JL_HR_DATA_TRANSFER_KEY", HealthDataType.HEART_RATE, 1),
        OXYGEN("JL_BO_DATA_TRANSFER_KEY", HealthDataType.BLOOD_OXYGEN, 3),
        BP("JL_BP_DATA_TRANSFER_KEY", HealthDataType.BLOOD_PRESSURE, 4),
        STRESS("JL_PRESSURE_DATA_TRANSFER_KEY", HealthDataType.STRESS, 8),
        SUGAR("JL_BLOODSUGAR_DATA_TRANSFER_KEY", HealthDataType.BLOOD_SUGAR, 9),
        TEMP("JL_TEMP_DATA_TRANSFER_KEY", HealthDataType.TEMPERATURE, 11),
        HRV("JL_HRV_DATA_TRANSFER_KEY", HealthDataType.HRV, 13);

        final String key;
        final int code;
        final int rnType;

        Metric(String key, HealthDataType type, int rnType) {
            this.key = key;
            this.code = type.getCode();
            this.rnType = rnType;
        }

        static Metric find(String key) {
            for (Metric metric : values()) {
                if (metric.key.equals(key)) return metric;
            }
            return null;
        }
    }

    private final Control control;
    private final BiConsumer<String, JSONObject> emit;
    private Session active;
    private boolean invalidated;

    RealtimeMeasurements(Control control, BiConsumer<String, JSONObject> emit) {
        this.control = control;
        this.emit = emit;
    }

    synchronized void control(String key, int state, IntConsumer reply) {
        Metric metric = Metric.find(key);
        if (invalidated || metric == null || (state != 0 && state != 1)) {
            reply.accept(-1);
            return;
        }
        if (active != null && (state == 1 || active.metric != metric)) {
            // Starting a new session would silently discard the SDK's current callback.
            reply.accept(-1);
            return;
        }
        if (active == null) active = new Session(metric);
        Session session = active;
        if (state == 1) {
            session.start = reply;
        } else {
            // The SDK delivers the stop result to the original start callback.
            session.stops.add(reply);
            if (session.stops.size() > 1) return;
        }
        try {
            control.send(state, metric.code, session);
        } catch (RuntimeException e) {
            session.finish(-1);
        }
    }

    synchronized void invalidate() {
        invalidated = true;
        if (active != null) active.finish(-1);
    }

    private final class Session implements HealthMeasurementCallback {
        final Metric metric;
        final List<IntConsumer> stops = new ArrayList<>();
        IntConsumer start;
        boolean started;

        Session(Metric metric) {
            this.metric = metric;
        }

        @Override public void onStarted() {
            synchronized (RealtimeMeasurements.this) {
                if (active != this || start == null) return;
                started = true;
                start.accept(0);
                start = null;
            }
        }

        @Override public void onData(HealthRealtimeValue data) {
            synchronized (RealtimeMeasurements.this) {
                if (active != this || data == null || data.getDataType() != metric.code) return;
                // The SDK already scales temperature and blood sugar.
                JSONObject event = payload(metric.rnType, data.getValue(), data.getTimestamp());
                if (metric == Metric.BP) event.put("diastolic", data.getExtraValue());
                emit.accept("rwfit:healthData", event);
            }
        }

        @Override public void onFinished(HealthMeasurementResult result) {
            synchronized (RealtimeMeasurements.this) {
                int code = result == null ? -1 : result.isSuccess() ? 0 : result.getErrorCode();
                finish(code);
            }
        }

        private void finish(int code) {
            if (active != this) return;
            active = null;
            if (start != null) start.accept(code == 0 ? -1 : code);
            if (started && !invalidated) emit.accept("rwfit:realtimeMeasureComplete", new JSONObject());
            for (IntConsumer stop : stops) stop.accept(code);
        }
    }

    // A count push is independent of any active controlOpen session.
    synchronized void onDevicePush(PushData data) {
        if (!invalidated && data.getType() == DevicePushType.MUSLIM_COUNT
                && data.getValue() instanceof MuslimCountItemBean item) {
            emit.accept("rwfit:healthData", payload(10, item.getCount(), item.getTimeMills()));
        }
    }

    private static JSONObject payload(int type, Number value, long timestamp) {
        JSONObject event = new JSONObject();
        event.put("dataType", type);
        event.put("dataValue", value);
        event.put("time", timestamp > 10_000_000_000L ? timestamp / 1000L : timestamp);
        return event;
    }
}
