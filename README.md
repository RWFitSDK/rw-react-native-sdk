# react-native-rwfit-ble

React Native TurboModule for the RWFIT BLE SDK. Android and iOS share one
TypeScript API with normalized fields, units, events, and error behavior.

This module is built against Android SDK `RW_SDK_V2.0.0_20260724` and iOS SDK
`RW_SDK_V2.0.0_20260831`.

## Demo preview

<p align="center">
  <img src=".github/assets/demo-home.PNG" alt="RWFIT React Native demo home screen on iOS" width="360" />
  <img src=".github/assets/demo-device.PNG" alt="RWFIT React Native demo device screen on iOS" width="360" />
</p>

## Requirements

- React Native `0.86.x` with the New Architecture enabled
- Android SDK `RW_SDK_V2.0.0_20260724`
- iOS SDK `RW_SDK_V2.0.0_20260831`
- Node.js `22.11.0+`
- Android minSdk 26
- iOS 15.1+; simulator builds are supported, while BLE features require a physical device

## Installation

Install a tagged GitHub release:

```sh
npm install github:RWFitSDK/rw-react-native-sdk#v0.0.7
```

Or add it directly to the application's `package.json`:

```json
{
  "dependencies": {
    "react-native-rwfit-ble": "github:RWFitSDK/rw-react-native-sdk#v0.0.7"
  }
}
```

The module uses React Native Autolinking. Do not manually register an Android
package or iOS pod.

For iOS, install pods after adding the dependency:

```sh
cd ios
pod install
```

## Documentation

- [Chinese integration guide](docs/integration_guide_zh.md)
- [English integration guide](docs/integration_guide_en.md)

The guides cover Android and iOS configuration, runtime permissions, scanning,
connection, device capability checks, API usage, event cleanup, and error
handling. The repository also includes a runnable React Native application in
`example/`.

## Development

```sh
npm install
npm run typecheck
npm test
npm pack --dry-run
```

Run the example:

```sh
cd example
npm install
npm start
```

In another terminal:

```sh
# Android
adb reverse tcp:8081 tcp:8081
npm run android

# iOS simulator (build and UI validation only; BLE requires a physical device)
npm run ios

# iOS physical device (select your own signing team in Xcode first)
cd ios && pod install && cd ..
npm run ios -- --device "Your iPhone Name"
```

## License

MIT
