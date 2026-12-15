import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import test from 'node:test';

const read = path => readFile(new URL(path, import.meta.url), 'utf8');
const android = await read('../android/src/main/java/com/rwfitble/RwfitBleModule.java');
const ios = await read('../ios/RwfitBle.mm');

test('Android forwards workout calories and speed in SDK units', () => {
  assert.match(android, /event\.put\("calorie", asInt\(data\.gettActivityCalorie\(\)\)\);/);
  assert.match(android, /report\.put\("calorie", item\.getCalorie\(\)\);/);
  assert.match(android, /report\.put\("speed", \(double\) item\.getSpeed\(\)\);/);
});

test('touch events are filtered from the shared device push stream', () => {
  assert.match(android, /addOnDevicePushListener\(devicePushListener\)/);
  assert.match(android, /removeOnDevicePushListener\(devicePushListener\)/);
  assert.match(android, /getType\(\) != DevicePushType\.TOUCH_EVENT/);
  assert.match(android, /if \(touch\.getKeyType\(\) == 2\) return;/);
  assert.match(ios, /if \(keyType == 2\) return;/);
  assert.match(ios, /name:BluetoothNotificationProtocolPush/);
  assert.match(ios, /!= DHDevicePushTypeTouchEvent\) return;/);
  assert.match(ios, /notification\.userInfo\[@"dataValue"\]/);
});

test('iOS exposes every ANCS switch declared by the bundled SDK', async () => {
  const header = await read(
    '../ios/Frameworks/DHBleSDK.xcframework/ios-arm64/DHBleSDK.framework/Headers/DHAncsSetModel.h',
  );
  const keys = Array.from(header.matchAll(/\bBOOL (is\w+);/g), m => m[1]);
  assert.ok(keys.includes('isCall'));
  for (const key of keys) {
    assert.ok(ios.includes(`@"${key}": @(model.${key})`), key);
  }
});

test('Android routes each timed getter and setter to the same health monitor', () => {
  const monitors = {
    HeartRate: 'HEART_RATE',
    BloodOxygen: 'BLOOD_OXYGEN',
    HRV: 'HRV',
    Stress: 'STRESS',
    BloodSugar: 'BLOOD_SUGAR',
    BloodPressure: 'BLOOD_PRESSURE',
    BodyTemperature: 'BODY_TEMPERATURE',
    PPG: 'PPG',
  };
  for (const [metric, type] of Object.entries(monitors)) {
    const monitor = `HealthMonitorType.${type}`;
    assert.ok(android.includes(`case "getTimed${metric}": getTimed(result, ${monitor})`), metric);
    assert.ok(android.includes(`case "setTimed${metric}": setTimed(call, result, ${monitor})`), metric);
  }
  assert.match(android, /getHealthMonitor\(type, new ReminderSettingCallback/);
  assert.match(android, /setHealthMonitor\(type, bean, new ReminderSettingCallback/);
});

test('Android uses controlOpen and forwards device pushes independently', () => {
  assert.match(android, /DHBleSdk\.INSTANCE\.controlOpen\(/);
  assert.match(android, /measurements\.onDevicePush\(data\)/);
  assert.doesNotMatch(android, /HealthDataBroCallback|HealthDataControlCallback|controlHealthDataJL/);
});

test('Android treats only workout error 201 as an empty report list', () => {
  const reports = android.slice(android.indexOf('private void getWorkoutReports('),
    android.indexOf('private JSONObject workoutReportPayload('));
  assert.match(reports, /if \(errorCode == 201\) \{\s*onResult\(Collections\.emptyList\(\)\);\s*return;\s*\}/);
  assert.match(reports, /result\.error\(errorCode, "getWorkoutReports failed"\)/);
});

test('Android distinguishes a disconnection from a connection failure', async () => {
  const manager = await read('../android/src/main/java/com/rwfitble/RWFitCallbackManager.java');
  assert.match(manager, /reason == RingBleError\.MANUAL_DISCONNECT\s*\|\| reason == RingBleError\.DISCONNECTED;/);
  assert.match(manager, /data\.put\("state", disconnected \? "disconnected" : "failed"\)/);
  assert.match(manager, /data\.put\("reason", reason != null \? reason\.name\(\) : "unknown"\)/);
});

test('iOS clears the menu on disconnect and filters callbacks after unbinding', () => {
  assert.match(ios, /"disconnect"\]\) \{\s*\[self clearFunctionMenu\]/);
  assert.match(ios, /centralManagerDidDisconnectPeripheral:[^}]*\[self clearFunctionMenu\]/);
  assert.match(ios, /clearFunctionMenu \{[^}]*self\.deviceFuncModel = nil/);
  assert.match(ios, /"unbind"\]\) \{[^}]*self\.bindingCleared = YES;[^}]*\[self clearFunctionMenu\]/);
  assert.match(ios, /centralManagerDidFunctionMenu:[^}]*self\.disconnected \|\| !\[self acceptsPeripheralUUID:uuid\]/);
  assert.match(ios, /generation != self\.bindingGeneration \|\| \(self\.bindingCleared && !disconnected\)/);
});

test('iOS forwards the Muslim count once from the shared push stream', () => {
  assert.doesNotMatch(ios, /BLE_KEY_APP_REAL_TIME_MUSLIM_COUNT/);
  const count = ios.slice(ios.indexOf('if (type == DHDevicePushTypeMuslimCount)'),
    ios.indexOf('if (type != DHDevicePushTypeTouchEvent)'));
  assert.match(count, /count = data\[@"value"\]/);
  assert.match(count, /timestamp = data\[@"timestamp"\]/);
  assert.match(count, /@"rwfit:healthData" data:@\{@"dataType": @10, @"dataValue": count, @"time": timestamp\}/);
});

test('Android unbind handles only its own ACK and actively releases Bluetooth', () => {
  const unbind = android.slice(android.indexOf('private void unbind('),
    android.indexOf('private void setUserInfo('));
  assert.match(android, /UNBIND_COMMAND_ID = 0x0301;/);
  assert.match(unbind, /if \(!DHBleSdk\.INSTANCE\.isBleConnected\(\)\) \{\s*finishUnbind\(binding, result\);\s*return;/);
  assert.match(unbind, /if \(msgId != UNBIND_COMMAND_ID \|\| completed\) return;/);
  assert.match(unbind, /Constants\.ERROR_DEVICE_UN_CONNECT\) \{\s*finishUnbind\(binding, result\)/);
  assert.match(unbind, /result\.error\(errorCode, "unbind failed"\)/);
  assert.match(unbind, /DHBleSdk\.INSTANCE\.unbindJL\(\)/);
  assert.match(unbind, /bindingToken = null;[\s\S]*DHBleSdk\.INSTANCE\.disconnect\(\)/);
  assert.match(android, /if \(disconnected && unbindWaitingForDisconnect != null\)/);
  assert.match(android, /binding != bindingToken \|\| \(binding == null && !disconnected\)/);
});
