import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import test from 'node:test';

const read = path => readFile(new URL(path, import.meta.url), 'utf8');

test('Bluetooth state is wired through native and TypeScript event layers', async () => {
  const [ios, android, spec, events, types, facade] = await Promise.all([
    read('../ios/RwfitBle.mm'),
    read('../android/src/main/java/com/rwfitble/RwfitBleModule.java'),
    read('../src/NativeRwfitBle.ts'),
    read('../src/events.ts'),
    read('../src/types.ts'),
    read('../src/RwfitBle.ts'),
  ]);

  assert.match(ios, /centralManagerDidUpdateState:\(BOOL\)isOn/);
  assert.match(ios, /emitOnBluetoothState/);
  assert.match(android, /BluetoothAdapter\.ACTION_STATE_CHANGED/);
  assert.match(android, /emitOnBluetoothState/);
  assert.match(spec, /readonly onBluetoothState:/);
  assert.match(events, /bluetoothState: 'rwfit:bluetoothState'/);
  assert.match(types, /'rwfit:bluetoothState': BluetoothStateEvent/);
  assert.match(facade, /onBluetoothState\(listener:/);
});
