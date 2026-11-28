package com.xmankevin.lightspot.util.calendar
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import com.xmankevin.lightspot.data.ithome.IthomeEventDetail
import java.util.concurrent.TimeUnit

object IthomeEventCalendarHelper {

    fun openCalendarForEvent(context: Context, detail: IthomeEventDetail) {
        val beginMs = detail.startInstant.toEpochMilli()
        val endMs = beginMs + TimeUnit.HOURS.toMillis(1)
        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, detail.title)
            .putExtra(CalendarContract.Events.EVENT_LOCATION, detail.displayPlace)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMs)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
            .putExtra(
                CalendarContract.Events.DESCRIPTION,
                "https://img.ithome.com/app/calendar/event_detail.html?id=${detail.eventId}",
            )
        try {
            context.startActivity(intent)
            Toast.makeText(context, "已打开日历", Toast.LENGTH_SHORT).show()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "未找到日历应用", Toast.LENGTH_SHORT).show()
        }
    }
}
