import Foundation
import UserNotifications
import NeonAuraCore

@MainActor final class IOSNotificationScheduler: NSObject, NotificationScheduling, UNUserNotificationCenterDelegate {
    private let center = UNUserNotificationCenter.current()
    override init() { super.init(); center.delegate = self }
    func updateSchedule(_ schedule: MusicPlaybackSchedule) async throws {
        let ids = ["NeonAuraMusicStart", "NeonAuraMusicStop"]; center.removePendingNotificationRequests(withIdentifiers: ids)
        guard schedule.enabled else { return }
        guard try await center.requestAuthorization(options: [.alert, .sound]) else { throw NeonError.unavailable("通知权限未开启；前台定时仍会执行") }
        for (enabled, hour, minute, id, title) in [(schedule.startEnabled, schedule.startHour, schedule.startMinute, ids[0], "定时音乐开始"), (schedule.stopEnabled, schedule.stopHour, schedule.stopMinute, ids[1], "定时音乐停止")] where enabled {
            let content = UNMutableNotificationContent(); content.title = title; content.body = "打开 NeonAuraPlay 执行播放计划"; content.sound = .default
            try await center.add(UNNotificationRequest(identifier: id, content: content, trigger: UNCalendarNotificationTrigger(dateMatching: DateComponents(hour: hour, minute: minute), repeats: schedule.repeatDaily)))
        }
    }
    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions { [.banner, .sound] }
}
