import Flutter
import AdSupport
import AppTrackingTransparency
import UIKit

@main
@objc class AppDelegate: FlutterAppDelegate, FlutterImplicitEngineDelegate {
  override func application(
    _ application: UIApplication,
    didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
  ) -> Bool {
    return super.application(application, didFinishLaunchingWithOptions: launchOptions)
  }

  func didInitializeImplicitFlutterEngine(_ engineBridge: FlutterImplicitEngineBridge) {
    GeneratedPluginRegistrant.register(with: engineBridge.pluginRegistry)
    registerAdvertisingIdentifierChannel(engineBridge.pluginRegistry)
  }

  private func registerAdvertisingIdentifierChannel(_ registry: FlutterPluginRegistry) {
    guard let registrar = registry.registrar(forPlugin: "AdvertisingIdentifierChannel") else {
      return
    }
    let channel = FlutterMethodChannel(
      name: "recommend_food_app/advertising_identifier",
      binaryMessenger: registrar.messenger()
    )

    channel.setMethodCallHandler { call, result in
      guard call.method == "getAdvertisingInfo" else {
        result(FlutterMethodNotImplemented)
        return
      }

      let manager = ASIdentifierManager.shared()
      var status = "unavailable"
      if #available(iOS 14, *) {
        switch ATTrackingManager.trackingAuthorizationStatus {
        case .authorized:
          status = "authorized"
        case .denied:
          status = "denied"
        case .notDetermined:
          status = "notDetermined"
        case .restricted:
          status = "restricted"
        @unknown default:
          status = "unknown"
        }
      }

      result([
        "idfa": manager.advertisingIdentifier.uuidString,
        "isAdvertisingTrackingEnabled": manager.isAdvertisingTrackingEnabled,
        "trackingAuthorizationStatus": status,
      ])
    }
  }
}
