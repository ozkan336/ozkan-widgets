import { StatusBar } from 'expo-status-bar';
import { useEffect, useState } from 'react';
import { Platform, Pressable, StyleSheet, Text, Vibration, View } from 'react-native';
import * as Notifications from 'expo-notifications';

const CHANNEL_ID = 'default';

Notifications.setNotificationHandler({
  handleNotification: async () => ({
    shouldShowBanner: true,
    shouldShowList: true,
    shouldPlaySound: true,
    shouldSetBadge: false,
  }),
});

async function setupNotifications(): Promise<boolean> {
  if (Platform.OS === 'android') {
    await Notifications.setNotificationChannelAsync(CHANNEL_ID, {
      name: 'Genel',
      importance: Notifications.AndroidImportance.HIGH,
      vibrationPattern: [0, 300, 200, 300],
    });
  }
  const current = await Notifications.getPermissionsAsync();
  if (current.granted) return true;
  const asked = await Notifications.requestPermissionsAsync();
  return asked.granted;
}

export default function App() {
  const [granted, setGranted] = useState<boolean | null>(null);
  const [status, setStatus] = useState('');

  useEffect(() => {
    setupNotifications().then(setGranted).catch(() => setGranted(false));
  }, []);

  async function sendTest() {
    Vibration.vibrate([0, 300, 200, 300]);
    const ok = granted || (await setupNotifications());
    setGranted(ok);
    if (!ok) {
      setStatus('Bildirim izni verilmedi. Ayarlardan açabilirsin.');
      return;
    }
    await Notifications.scheduleNotificationAsync({
      content: { title: 'Özkan Widgets', body: 'Test bildirimi çalışıyor ✅' },
      trigger: null,
    });
    setStatus('Test bildirimi gönderildi.');
  }

  return (
    <View style={styles.container}>
      <Text style={styles.title}>Özkan Widgets</Text>
      <Text style={styles.sub}>
        Bildirim izni: {granted === null ? '...' : granted ? 'açık' : 'kapalı'}
      </Text>
      <Pressable style={styles.button} onPress={sendTest}>
        <Text style={styles.buttonText}>Test bildirimi + titreşim</Text>
      </Pressable>
      {status ? <Text style={styles.sub}>{status}</Text> : null}
      <StatusBar style="auto" />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#fff', alignItems: 'center', justifyContent: 'center', padding: 24, gap: 16 },
  title: { fontSize: 26, fontWeight: 'bold' },
  sub: { fontSize: 15, color: '#475569', textAlign: 'center' },
  button: { backgroundColor: '#1E293B', paddingVertical: 14, paddingHorizontal: 24, borderRadius: 12 },
  buttonText: { color: '#fff', fontSize: 16, fontWeight: '600' },
});
