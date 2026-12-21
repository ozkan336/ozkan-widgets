import type { ConfigContext, ExpoConfig } from 'expo/config';

// app.json'daki ayarları alır; sadece versionCode'u CI'dan (GitHub run number) ayarlar.
export default ({ config }: ConfigContext): ExpoConfig => {
  const versionCode = Number(process.env.VERSION_CODE ?? config.android?.versionCode ?? 1);
  return {
    ...(config as ExpoConfig),
    android: { ...config.android, versionCode },
  };
};
