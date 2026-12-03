# Keep DeviceAdminReceiver and services referenced in AndroidManifest.xml
-keep public class com.example.guard.guard.AdminReceiver
-keep public class com.example.guard.guard.GuardAccessibilityService
-keep public class com.example.guard.vpn.DnsVpnService
-keep public class com.example.guard.boot.BootReceiver
-keep public class com.example.guard.boot.WatchdogWorker
