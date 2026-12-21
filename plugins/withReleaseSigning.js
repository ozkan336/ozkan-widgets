// Release build'i CI'daki keystore ile imzalar ve debuggable=false yapar.
// Keystore bilgileri ortam değişkenlerinden okunur (GitHub Secrets):
//   ANDROID_KEYSTORE_PATH, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD
const { withAppBuildGradle } = require('expo/config-plugins');

const RELEASE_SIGNING = `
        release {
            storeFile file(System.getenv("ANDROID_KEYSTORE_PATH") ?: "missing.jks")
            storePassword System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias System.getenv("ANDROID_KEY_ALIAS")
            keyPassword System.getenv("ANDROID_KEY_PASSWORD")
        }`;

module.exports = function withReleaseSigning(config) {
  return withAppBuildGradle(config, (cfg) => {
    let g = cfg.modResults.contents;
    if (g.includes('ANDROID_KEYSTORE_PATH')) return cfg;

    const signingRe = /signingConfigs\s*\{/;
    if (!signingRe.test(g)) throw new Error('withReleaseSigning: signingConfigs block not found');
    g = g.replace(signingRe, (m) => m + RELEASE_SIGNING);

    const releaseRe = /(buildTypes\s*\{[\s\S]*?release\s*\{)([\s\S]*?)signingConfig\s+signingConfigs\.debug/;
    if (!releaseRe.test(g)) throw new Error('withReleaseSigning: release buildType signingConfig not found');
    g = g.replace(
      releaseRe,
      (_m, head, body) => `${head}${body}signingConfig signingConfigs.release\n            debuggable false`
    );

    cfg.modResults.contents = g;
    return cfg;
  });
};
