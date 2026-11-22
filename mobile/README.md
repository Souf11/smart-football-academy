# Ionic client

Run `npm ci` and `npm start` from this directory. The development server listens on `http://localhost:8100` and proxies `/api` to `http://localhost:8080` by default. Set `SFA_API_PROXY_TARGET` before starting Angular if the gateway uses another address. The gateway’s authentication configuration must advertise a Keycloak issuer reachable by the browser.

## Native builds

Set `SFA_NATIVE_API_BASE` to the device-reachable HTTPS gateway address ending in `/api/v1`, then run `npm run build:native` and `npx cap sync`. The generated `www/index.html` contains the configured address. Capacitor’s platform directories are generated locally with `npx cap add android` or `npx cap add ios`. An iOS build requires macOS and Xcode.

Register `com.smartfootball.academy://oidc/retour` as an allowed redirect and post-logout redirect for the Keycloak mobile client. Allow `https://localhost` for Android and `capacitor://localhost` for iOS in both Keycloak web origins and gateway CORS. Configure Keycloak with a public HTTPS issuer reachable by the device.

Register the callback URL scheme with the platform so the system browser can return to the app.

- On Android, add this intent filter to the main activity in `android/app/src/main/AndroidManifest.xml`.

  ```xml
  <intent-filter>
      <action android:name="android.intent.action.VIEW" />
      <category android:name="android.intent.category.DEFAULT" />
      <category android:name="android.intent.category.BROWSABLE" />
      <data android:scheme="com.smartfootball.academy" android:host="oidc" android:path="/retour" />
  </intent-filter>
  ```

- On iOS, add `com.smartfootball.academy` under URL Schemes for a URL Type in the app target, or as a `CFBundleURLSchemes` string under `CFBundleURLTypes` in `ios/App/App/Info.plist`.

Platform push delivery requires native provider credentials and the academy notification provider configuration. Configure the native [Capacitor Push Notifications plugin](https://capacitorjs.com/docs/v6/apis/push-notifications) and set the backend push provider before enabling it in the app.
