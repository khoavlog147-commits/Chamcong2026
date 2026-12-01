package com.example.data

import com.example.data.model.TimeEntry
import com.example.data.model.UserConfig
import com.example.viewmodel.SalarySummary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ShiftConfig(
    val shiftId: String,
    val shiftType: String, // "DAY", "DAY_REST", "NIGHT"
    val startTime: String, // "HH:mm"
    val endTime: String,   // "HH:mm"
    val checkInWindowStart: String,
    val checkInWindowEnd: String,
    val checkOutWindowStart: String,
    val checkOutWindowEnd: String,
    val breakHours: Double,
    val standardHours: Double = 8.0
)

object SalaryCalculator {

    val SHIFTS = mapOf(
        "ca1" to ShiftConfig(
            shiftId = "ca1",
            shiftType = "DAY",
            startTime = "07:30",
            endTime = "16:30",
            checkInWindowStart = "07:00",
            checkInWindowEnd = "07:30",
            checkOutWindowStart = "16:30",
            checkOutWindowEnd = "17:00",
            breakHours = 1.0,
            standardHours = 8.0
        ),
        "ca2" to ShiftConfig(
            shiftId = "ca2",
            shiftType = "DAY_REST",
            startTime = "07:30",
            endTime = "16:30",
            checkInWindowStart = "07:00",
            checkInWindowEnd = "07:30",
            checkOutWindowStart = "16:30",
            checkOutWindowEnd = "17:00",
            breakHours = 1.5,
            standardHours = 8.0
        ),
        "ca_dem" to ShiftConfig(
            shiftId = "ca_dem",
            shiftType = "NIGHT",
            startTime = "19:30",
            endTime = "04:30",
            checkInWindowStart = "19:00",
            checkInWindowEnd = "19:30",
            checkOutWindowStart = "04:30",
            checkOutWindowEnd = "05:00",
            breakHours = 1.0,
            standardHours = 8.0
        )
    )

    fun getShiftForEntry(entry: TimeEntry): ShiftConfig {
        val shiftId = entry.shiftId
        if (shiftId != null && SHIFTS.containsKey(shiftId)) {
            return SHIFTS[shiftId]!!
        }
        if (entry.shiftType == "NIGHT" || entry.dayType == "NIGHT") {
            return SHIFTS["ca_dem"]!!
        }
        // Fallback: detect based on old data or check-in time
        val inTime = entry.checkInTime ?: return SHIFTS["ca1"]!!
        val cal = threadLocalCal.get() ?: Calendar.getInstance()
        cal.timeInMillis = inTime
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        if (hour >= 15 || hour < 6) {
            return SHIFTS["ca_dem"]!!
        }
        val outTime = entry.checkOutTime
        if (outTime != null) {
            cal.timeInMillis = outTime
            val outHour = cal.get(Calendar.HOUR_OF_DAY)
            val outMin = cal.get(Calendar.MINUTE)
            val outTotalMin = outHour * 60 + outMin
            if (outTotalMin >= 19 * 60 + 45) { // 19:45
                return SHIFTS["ca2"]!!
            }
        }
        return SHIFTS["ca1"]!!
    }

    private val threadLocalCal = ThreadLocal.withInitial { Calendar.getInstance() }

    private fun getMillisForTime(baseTimeMs: Long, timeStr: String, dayOffset: Int = 0): Long {
        val cal = threadLocalCal.get() ?: Calendar.getInstance()
        cal.timeInMillis = baseTimeMs
        val colonIdx = timeStr.indexOf(':')
        val hour = if (colonIdx >= 0) timeStr.substring(0, colonIdx).toIntOrNull() ?: 0 else 0
        val min = if (colonIdx >= 0) timeStr.substring(colonIdx + 1).toIntOrNull() ?: 0 else 0
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, min)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (dayOffset != 0) {
            cal.add(Calendar.DAY_OF_MONTH, dayOffset)
        }
        return cal.timeInMillis
    }

    fun normalizeDateToDmy(dateStr: String): String {
        val s = dateStr.trim()
        if (s.contains("-")) {
            val parts = s.split("-")
            if (parts.size == 3) {
                return if (parts[0].length == 4) {
                    // yyyy-MM-dd -> dd/MM/yyyy
                    val dd = parts[2].padStart(2, '0')
                    val mm = parts[1].padStart(2, '0')
                    val yyyy = parts[0]
                    "$dd/$mm/$yyyy"
                } else if (parts[2].length == 4) {
                    // dd-MM-yyyy -> dd/MM/yyyy
                    val dd = parts[0].padStart(2, '0')
                    val mm = parts[1].padStart(2, '0')
                    val yyyy = parts[2]
                    "$dd/$mm/$yyyy"
                } else {
                    s.replace("-", "/")
                }
            }
        } else if (s.contains("/")) {
            val parts = s.split("/")
            if (parts.size == 3) {
                val dd = parts[0].padStart(2, '0')
                val mm = parts[1].padStart(2, '0')
                val yyyy = parts[2]
                return "$dd/$mm/$yyyy"
            }
        }
        return s.replace("-", "/")
    }

    fun parseShiftDuration(lichTrinh: String): Double {
        try {
            val parts = lichTrinh.split("-")
            if (parts.size == 2) {
                val startParts = parts[0].trim().split(":")
                val endParts = parts[1].trim().split(":")
                if (startParts.size == 2 && endParts.size == 2) {
                    val startHour = startParts[0].trim().toDoubleOrNull() ?: 7.5
                    val startMin = startParts[1].trim().toDoubleOrNull() ?: 0.0
                    val endHour = endParts[0].trim().toDoubleOrNull() ?: 19.5
                    val endMin = endParts[1].trim().toDoubleOrNull() ?: 0.0
                    
                    var diff = (endHour + endMin / 60.0) - (startHour + startMin / 60.0)
                    if (diff < 0) {
                        diff += 24.0 // Xử lý nếu là ca đêm qua ngày hôm sau
                    }
                    return diff
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return 12.0 // Ca mặc định 12 tiếng nếu parse lỗi hoặc không có định dạng hợp lệ
    }

    fun normalizeToYmd(dateStr: String): String {
        val s = dateStr.trim()
        if (s.contains("/")) {
            val parts = s.split("/")
            if (parts.size == 3) {
                val dd = parts[0].padStart(2, '0')
                val mm = parts[1].padStart(2, '0')
                val yyyy = parts[2]
                return "$yyyy-$mm-$dd"
            }
        } else if (s.contains("-")) {
            val parts = s.split("-")
            if (parts.size == 3) {
                if (parts[0].length == 4) {
                    val yyyy = parts[0]
                    val mm = parts[1].padStart(2, '0')
                    val dd = parts[2].padStart(2, '0')
                    return "$yyyy-$mm-$dd"
                } else if (parts[2].length == 4) {
                    val dd = parts[0].padStart(2, '0')
                    val mm = parts[1].padStart(2, '0')
                    val yyyy = parts[2]
                    return "$yyyy-$mm-$dd"
                }
            }
        }
        return s
    }

    fun isAnnualLeaveType(dayType: String?): Boolean {
        if (dayType.isNullOrBlank()) return false
        val upper = dayType.uppercase(Locale.ROOT)
        if (isHolidayLeaveType(dayType)) return false
        if (upper.contains("UNPAID") || upper.contains("UNAUTHORIZED") || upper.contains("KP") || 
            upper.contains("KHONG") || upper.contains("KHÔNG") || upper.contains("THƯỜNG") || 
            upper.contains("THUONG") || upper.contains("NORMAL_LEAVE")) {
            return false
        }
        return upper == "PAID_LEAVE" || upper == "PAIDLEAVE" || upper == "NP" || 
               upper == "PHEP_NAM" || upper == "PHÉP NĂM" || upper == "PHEP NAM" || upper == "ANNUAL_LEAVE" ||
               upper.contains("PAID") || upper.contains("PHÉP NĂM") || upper.contains("PHEP NAM")
    }

    fun isHolidayLeaveType(dayType: String?): Boolean {
        if (dayType.isNullOrBlank()) return false
        val upper = dayType.uppercase(Locale.ROOT)
        if (upper == "HOLIDAY") return false
        return upper == "HOLIDAY_LEAVE" || upper == "HOLIDAYLEAVE" || upper == "PAIDHOLIDAYLEAVE" ||
               upper == "LỄ" || upper == "LE" || upper == "NGHỈ LỄ" || upper == "NGHI LE" || upper == "NGHI_LE" ||
               (upper.contains("HOLIDAY") && upper.contains("LEAVE")) ||
               (upper.contains("LỄ") && !upper.contains("LÀM"))
    }

    fun isPaidLeaveType(dayType: String?): Boolean {
        return isAnnualLeaveType(dayType) || isHolidayLeaveType(dayType)
    }

    fun isUnauthorizedLeaveType(dayType: String?): Boolean {
        if (dayType.isNullOrBlank()) return false
        val upper = dayType.uppercase(Locale.ROOT)
        return upper == "UNAUTHORIZED_LEAVE" || upper == "UNAUTHORIZEDLEAVE" ||
               upper == "KP" || upper == "KHONGPHEP" || upper == "ABSENT" ||
               upper.contains("UNAUTHORIZED") || upper.contains("KHÔNG PHÉP") || upper.contains("KHONG PHEP")
    }

    fun isUnpaidLeaveType(dayType: String?): Boolean {
        if (dayType.isNullOrBlank()) return false
        val upper = dayType.uppercase(Locale.ROOT)
        return isUnauthorizedLeaveType(dayType) ||
               upper == "UNPAID_LEAVE" || upper == "UNPAIDLEAVE" ||
               upper.contains("UNPAID") ||
               upper.contains("KHÔNG LƯƠNG") || upper.contains("KHONG LUONG") ||
               upper.contains("THƯỜNG") || upper.contains("THUONG") || upper == "PHÉP THƯỜNG" || upper == "PHEP THUONG"
    }

    fun isLeaveType(dayType: String?): Boolean {
        if (dayType.isNullOrBlank()) return false
        val upper = dayType.uppercase(Locale.ROOT)
        return isPaidLeaveType(dayType) || isUnpaidLeaveType(dayType) ||
               upper == "PAID" || upper == "UNPAID" || upper == "UNAUTHORIZED" ||
               upper == "NP" || upper == "PHEP" || upper == "KP" || upper == "KHONGPHEP" || upper == "ABSENT" ||
               upper.contains("LEAVE") || upper.contains("PHÉP") || upper.contains("PHEP") || upper.contains("NGHỈ") || upper.contains("NGHI") ||
               upper.contains("LỄ")
    }

    fun computeEffectiveBreakHours(shift: ShiftConfig, rawSpanHours: Double, configuredBreak: Double): Double {
        if (configuredBreak <= 0.0) return 0.0
        return if (shift.shiftType == "NIGHT") {
            // Bestar night shift (19:30 - 04:30, OT 04:30 - 07:30): 1h mid-shift break only, no 30m break before night OT
            configuredBreak.coerceAtMost(1.0)
        } else {
            // Day shift: 1h lunch break (11:30 - 12:30); if staying for afternoon OT (>= 17:00, span >= 9.5h), include 30m break (16:30 - 17:00)
            if (rawSpanHours < 9.5) configuredBreak.coerceAtMost(1.0) else configuredBreak
        }
    }

    /**
     * Step 1 - 6: Process and calculate single record details.
     * Returns a new TimeEntry with populated/re-calculated fields.
     */
    fun calculateSingleEntry(entry: TimeEntry, config: UserConfig? = null): TimeEntry {
        if (isLeaveType(entry.dayType)) {
            val workD = if (isPaidLeaveType(entry.dayType)) 1.0 else 0.0
            return entry.copy(
                workDay = workD,
                otHours = 0.0,
                lateMinutes = 0,
                earlyLeaveMinutes = 0,
                rawCheckIn = null,
                rawCheckOut = null,
                normalizedCheckIn = null,
                normalizedCheckOut = null
            )
        }

        val hasTimes = entry.checkInTime != null && entry.checkOutTime != null
        val workingEntry = entry

        val rawInRaw = workingEntry.checkInTime ?: return workingEntry.copy(workDay = 0.0, otHours = 0.0, lateMinutes = 0, earlyLeaveMinutes = 0)
        // Round to nearest minute to avoid sub-minute floating point variance across different days
        val rawIn = Math.round(rawInRaw / 60000.0) * 60000L
        val rawOutRaw = workingEntry.checkOutTime
        val rawOut = rawOutRaw?.let { Math.round(it / 60000.0) * 60000L }

        // 1. Load Shift configuration
        val shift = getShiftForEntry(workingEntry)

        // 2. Normalization
        val stdInMs = getMillisForTime(rawIn, shift.startTime, 0)

        // Check-In Normalization: Early check-in buffer is 30 minutes. 
        // Any check-in at or before standard start time (stdInMs) is normalized to stdInMs.
        val normInMs = if (rawIn <= stdInMs) {
            stdInMs
        } else {
            rawIn
        }

        // Check-Out Normalization: Any check-out within the shift's check-out window (stdOutMs to checkOutWindowEnd)
        // is normalized to standard shift end (stdOutMs), so no extra OT or variation is counted.
        // Any check-out exceeding the window is kept raw to count extra OT. Any check-out before standard end is kept raw (early leave).
        val normOutMs = if (rawOut != null) {
            val dayOffset = if (shift.shiftType == "NIGHT") 1 else 0
            val stdOutMs = getMillisForTime(rawIn, shift.endTime, dayOffset)

            if (rawOut >= stdOutMs) {
                val diffMs = rawOut - stdOutMs
                if (diffMs < 30 * 60000L) {
                    stdOutMs
                } else {
                    rawOut
                }
            } else {
                rawOut
            }
        } else {
            null
        }

        // 3. Late Check-In Minutes
        val lateMin = if (normInMs > stdInMs) {
            ((normInMs - stdInMs) / 60000.0).toInt()
        } else {
            0
        }

        // 4. Early Leave Minutes
        val earlyLeaveMin = if (normOutMs != null) {
            val dayOffset = if (shift.shiftType == "NIGHT") 1 else 0
            val stdOutMs = getMillisForTime(rawIn, shift.endTime, dayOffset)
            if (normOutMs < stdOutMs) {
                ((stdOutMs - normOutMs) / 60000.0).toInt()
            } else {
                0
            }
        } else {
            0
        }

        val resolvedBreakDeduction = workingEntry.customBreakDeduction ?: config?.tinhKhauTruNghi ?: (shift.breakHours > 0.0)
        val configuredBreak = config?.soGioNghiGiaiLao ?: shift.breakHours
        val rawSpanHours = if (normOutMs != null) (normOutMs - normInMs) / 3600000.0 else 0.0
        val breakHrsToUse = if (resolvedBreakDeduction) {
            computeEffectiveBreakHours(shift, rawSpanHours, configuredBreak)
        } else {
            0.0
        }

        // 5. Calculate WorkDay according to company rules
        val maxLateOrEarly = Math.max(lateMin, earlyLeaveMin)
        val workD = if (rawOut == null) {
            // Checked in but still working
            if (lateMin < 15) 1.0 else if (lateMin < 120) 0.5 else 0.0
        } else {
            // Completed check-out: Calculate actual hours worked
            val outMs = normOutMs ?: rawOut
            val workedHrs = (outMs - normInMs) / 3600000.0
            val actualWorkedHrs = (workedHrs - breakHrsToUse).coerceAtLeast(0.0)
            when {
                actualWorkedHrs >= 8.0 -> 1.0
                maxLateOrEarly < 15 && actualWorkedHrs >= 7.5 -> 1.0
                actualWorkedHrs >= 4.0 -> 0.5
                maxLateOrEarly < 120 -> 0.5
                else -> 0.0
            }
        }

        // 6. Calculate OT Hours according to shift
        val otHrs = if (normOutMs != null) {
            val workedHrs = (normOutMs - normInMs) / 3600000.0
            val actualWorkedHrs = (workedHrs - breakHrsToUse).coerceAtLeast(0.0)
            (actualWorkedHrs - shift.standardHours).coerceAtLeast(0.0)
        } else {
            0.0
        }

        return workingEntry.copy(
            shiftId = shift.shiftId,
            shiftType = shift.shiftType,
            rawCheckIn = rawIn,
            rawCheckOut = rawOut,
            normalizedCheckIn = normInMs,
            normalizedCheckOut = normOutMs,
            workDay = workD,
            otHours = otHrs,
            lateMinutes = lateMin,
            earlyLeaveMinutes = earlyLeaveMin,
            customBreakDeduction = resolvedBreakDeduction,
            customBreakHours = breakHrsToUse
        )
    }

    fun calculateAllowanceValue(
        fieldName: String,
        allowanceValue: Double,
        calcType: String,
        totalWorkDays: Double,
        comCaCount: Int,
        comOtCount: Int,
        nightShiftsCount: Int,
        scheduledDaysSoFar: Int,
        totalScheduledDaysInMonth: Int
    ): Double {
        val stdDays = totalScheduledDaysInMonth.toDouble().coerceAtLeast(1.0)
        return when (calcType) {
            "MONTHLY_PRO_RATED" -> {
                val ratio = (totalWorkDays / stdDays).coerceAtMost(1.0)
                allowanceValue * ratio
            }
            "MONTHLY_FLAT" -> {
                allowanceValue
            }
            "PER_WORK_DAY" -> {
                if (fieldName == "pcComCa") {
                    comCaCount * allowanceValue
                } else {
                    totalWorkDays * allowanceValue
                }
            }
            "OT_MEAL_GE_2H", "OT_MEAL_GE_1H" -> {
                comOtCount * allowanceValue
            }
            "PER_NIGHT_SHIFT" -> {
                nightShiftsCount * allowanceValue
            }
            else -> {
                val ratio = (totalWorkDays / stdDays).coerceAtMost(1.0)
                allowanceValue * ratio
            }
        }
    }

    /**
     * Steps 7 & 8: Calculate Diligence and Monthly Salary Summary
     */
    fun calculateMonthlySalary(
        entries: List<TimeEntry>,
        config: UserConfig,
        scheduledDaysSoFar: Int,
        totalScheduledDaysInMonth: Int,
        earliestDate: String?,
        selectedMonth: String,
        todayStr: String,
        isCurrentSelectedMonth: Boolean,
        holidayDatesInMonth: Set<String>,
        includeFuturePaidLeave: Boolean = false,
        tamUng: Double = 0.0
    ): SalarySummary {
        val luongBasic = config.luongCoBan
        val stdMonthDays = totalScheduledDaysInMonth.toDouble().coerceAtLeast(1.0)
        val dailySalary = luongBasic / stdMonthDays
        val hourlySalary = dailySalary / 8.0

        // Process all entries through steps 1-6
        val processedEntries = entries.map { calculateSingleEntry(it, config) }

        // Identify which holiday dates have been worked (have check-in logged)
        val workedHolidayDates = processedEntries.filter { e ->
            val normD = normalizeToYmd(e.date)
            (holidayDatesInMonth.contains(e.date) || holidayDatesInMonth.contains(normD)) && e.rawCheckIn != null
        }.map { normalizeToYmd(it.date) }.toSet()

        // Unworked holidays automatically merit full 1-day standard salary as a Holiday Leave
        val unworkedHolidaysCount = (holidayDatesInMonth - workedHolidayDates).size

        // Aggregators
        var totalWorkDays = unworkedHolidaysCount.toDouble()
        var actualPresenceDaysCount = 0.0 // Do not include unworked holidays in physical presence
        var actualStandardWorkingDaysCount = 0.0 // Standard weekdays physically worked (not Sundays, not holidays, not leaves)
        var totalStandardHours = unworkedHolidaysCount * 8.0
        var totalOtDayHours = 0.0
        var totalOtNightHours = 0.0
        var totalOtLeHours = 0.0
        var totalSundayHours = 0.0
        var totalSundayDayHours = 0.0
        var totalSundayNightHours = 0.0

        var otDayPay = 0.0
        var otLePay = 0.0
        var otNightPay = 0.0
        var sundayDayPay = 0.0
        var sundayNightPay = 0.0
        var sundayPay = 0.0
        var totalCongCaDemHours = 0.0
        var congCaDemPay = 0.0
        var nightShiftsCount = 0

        val breakHours = if (config.tinhKhauTruNghi) config.soGioNghiGiaiLao else 0.0

        val normTodayStr = normalizeToYmd(todayStr)

        for (e in processedEntries) {
            val normEntryDate = normalizeToYmd(e.date)
            // Do not calculate future days in current month if unworked (for Actual Salary)
            if (isCurrentSelectedMonth && normEntryDate > normTodayStr && e.rawCheckIn == null) {
                if (includeFuturePaidLeave) {
                    val isPaidLeave = isPaidLeaveType(e.dayType)
                    val isHoliday = holidayDatesInMonth.contains(e.date) || holidayDatesInMonth.contains(normEntryDate) || holidayDatesInMonth.contains(normalizeDateToDmy(e.date))
                    if (!isPaidLeave && !isHoliday) {
                        continue
                    }
                } else {
                    continue
                }
            }

            val isHolidayDateVal = holidayDatesInMonth.contains(e.date) || holidayDatesInMonth.contains(normEntryDate) || holidayDatesInMonth.contains(normalizeDateToDmy(e.date))
            if (isHolidayDateVal && e.rawCheckIn == null) {
                // Already counted automatically as unworked holiday, skip processing to avoid duplication
                continue
            }

            if (isPaidLeaveType(e.dayType)) {
                totalWorkDays += 1.0
                // Paid leaves are not physical presence days, so we do not increment actualPresenceDaysCount or actualStandardWorkingDaysCount
                totalStandardHours += 8.0
                continue
            }
            if (isUnpaidLeaveType(e.dayType)) {
                continue
            }

            if (e.rawCheckIn == null) continue

            // Night shift count
            val isNight = e.shiftType == "NIGHT"
            if (isNight) {
                nightShiftsCount++
            }

            val isSundayVal = e.dayType == "SUNDAY" || isSunday(e.date)

            // If checked-in but currently working (no check-out yet)
            if (e.rawCheckOut == null && e.isWorking) {
                if (isSundayVal) {
                    actualPresenceDaysCount++
                    val activeHours = 8.0
                    totalSundayHours += activeHours
                    if (isNight) {
                        totalSundayNightHours += activeHours
                        sundayNightPay += activeHours * hourlySalary * config.heSoOtChuNhatDem
                    } else {
                        totalSundayDayHours += activeHours
                        sundayDayPay += activeHours * hourlySalary * config.heSoOtChuNhat
                    }
                    sundayPay = sundayDayPay + sundayNightPay
                } else {
                    totalWorkDays += e.workDay
                    actualPresenceDaysCount++
                    if (!isHolidayDateVal) {
                        actualStandardWorkingDaysCount += e.workDay
                    }
                    val activeStdHours = e.workDay * 8.0
                    totalStandardHours += activeStdHours
                    if (!isHolidayDateVal && e.dayType != "HOLIDAY" && isNight && activeStdHours > 0.0) {
                        totalCongCaDemHours += activeStdHours
                        congCaDemPay += activeStdHours * hourlySalary * (config.heSoCongCaDem - 1.0)
                    }
                }
                continue
            }

            if (e.rawCheckOut == null) continue

            val eBreakHours = e.customBreakHours ?: breakHours

            // Standard Day Work Contribution
            if (isSundayVal) {
                actualPresenceDaysCount++
                val workedHrs = (e.normalizedCheckOut!! - e.normalizedCheckIn!!) / 3600000.0
                val actualHours = (workedHrs - eBreakHours).coerceAtLeast(0.0)
                totalSundayHours += actualHours
                if (isNight) {
                    totalSundayNightHours += actualHours
                    sundayNightPay += actualHours * hourlySalary * config.heSoOtChuNhatDem
                } else {
                    totalSundayDayHours += actualHours
                    sundayDayPay += actualHours * hourlySalary * config.heSoOtChuNhat
                }
                sundayPay = sundayDayPay + sundayNightPay
            } else {
                totalWorkDays += e.workDay
                actualPresenceDaysCount++
                if (!isHolidayDateVal) {
                    actualStandardWorkingDaysCount += e.workDay
                }
                
                val workedHrs = (e.normalizedCheckOut!! - e.normalizedCheckIn!!) / 3600000.0
                val actualHours = (workedHrs - eBreakHours).coerceAtLeast(0.0)
                val finalStandardHours = actualHours.coerceAtMost(8.0)
                totalStandardHours += finalStandardHours

                if (!isHolidayDateVal && e.dayType != "HOLIDAY" && isNight && finalStandardHours > 0.0) {
                    totalCongCaDemHours += finalStandardHours
                    congCaDemPay += finalStandardHours * hourlySalary * (config.heSoCongCaDem - 1.0)
                }

                val finalOtHours = e.otHours
                if (finalOtHours > 0.0) {
                    if (e.dayType == "HOLIDAY") {
                        totalOtLeHours += finalOtHours
                        otLePay += finalOtHours * (hourlySalary * config.heSoOtNgayLe)
                    } else if (e.shiftType == "NIGHT") {
                        totalOtNightHours += finalOtHours
                        otNightPay += finalOtHours * (hourlySalary * config.heSoOtDem)
                    } else {
                        totalOtDayHours += finalOtHours
                        otDayPay += finalOtHours * (hourlySalary * config.heSoOtNgayThuong)
                    }
                }
            }
        }

        // Calculate counts for meal and OT allowances
        var comCaCount = 0
        var comOtCount = 0
        val otMealThreshold = if (config.getCalcTypeFor("pcComOt") == "OT_MEAL_GE_1H") 1.0 else 2.0

        for (e in processedEntries) {
            val normEntryDate = normalizeToYmd(e.date)
            if (isCurrentSelectedMonth && normEntryDate > normTodayStr && e.rawCheckIn == null) {
                continue
            }
            if (e.rawCheckIn == null) continue

            // comCaCount: Full shift (workDay >= 1.0)
            if (e.workDay >= 1.0) {
                comCaCount++
            }
            
            // comOtCount: Default >= 2.0h (Bestar rule) or >= 1.0h when OT_MEAL_GE_1H selected
            if (e.otHours >= otMealThreshold) {
                comOtCount++
            }
        }

        // 7. Evaluate leave / discipline counters (Bestar Rules)
        val normEarliestDate = earliestDate?.let { normalizeToYmd(it) }
        val activeMonthEntries = processedEntries.filter { e ->
            val normD = normalizeToYmd(e.date)
            (normEarliestDate == null || normD >= normEarliestDate) &&
                (!isCurrentSelectedMonth || normD <= normTodayStr || e.rawCheckIn != null || isLeaveType(e.dayType))
        }
        val unauthorizedLeaveDays = activeMonthEntries.count { isUnauthorizedLeaveType(it.dayType) }
        val personalLeaveDays = activeMonthEntries.count { isUnpaidLeaveType(it.dayType) && !isUnauthorizedLeaveType(it.dayType) }
        val forgotPunchCount = activeMonthEntries.count { it.isForgotPunch }
        val totalLateEarlyMinutes = activeMonthEntries
            .filter { !isLeaveType(it.dayType) && it.rawCheckIn != null }
            .sumOf { it.lateMinutes + it.earlyLeaveMinutes }

        // Dynamic Allowance Calculation Engine based on Calculation Types
        val pcKyThuatPr = calculateAllowanceValue("pcKyThuat", config.pcKyThuat, config.getCalcTypeFor("pcKyThuat"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcTrachNhiemPr = calculateAllowanceValue("pcTrachNhiem", config.pcTrachNhiem, config.getCalcTypeFor("pcTrachNhiem"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcChucVuPr = calculateAllowanceValue("pcChucVu", config.pcChucVu, config.getCalcTypeFor("pcChucVu"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcHieuSuatBase = calculateAllowanceValue("pcHieuSuat", config.pcHieuSuat, config.getCalcTypeFor("pcHieuSuat"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcHieuSuatPr = when {
            unauthorizedLeaveDays == 1 -> pcHieuSuatBase * 0.5
            unauthorizedLeaveDays > 1 -> 0.0
            else -> pcHieuSuatBase
        }
        val pcSanPhamPr = calculateAllowanceValue("pcSanPham", config.pcSanPham, config.getCalcTypeFor("pcSanPham"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcComCaPr = calculateAllowanceValue("pcComCa", config.pcComCa, config.getCalcTypeFor("pcComCa"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcComOtPr = calculateAllowanceValue("pcComOt", config.pcComOt, config.getCalcTypeFor("pcComOt"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcNhaOPr = calculateAllowanceValue("pcNhaO", config.pcNhaO, config.getCalcTypeFor("pcNhaO"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcDocHaiPr = calculateAllowanceValue("pcDocHai", config.pcDocHai, config.getCalcTypeFor("pcDocHai"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcDtDoanhThuPr = calculateAllowanceValue("pcDtDoanhThu", config.pcDtDoanhThu, config.getCalcTypeFor("pcDtDoanhThu"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcXangXePr = calculateAllowanceValue("pcXangXe", config.pcXangXe, config.getCalcTypeFor("pcXangXe"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcThamNienPr = calculateAllowanceValue("pcThamNien", config.pcThamNien, config.getCalcTypeFor("pcThamNien"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        val pcKhac1Pr = calculateAllowanceValue("pcKhac1", config.pcKhac1, config.getCalcTypeFor("pcKhac1"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)
        
        // pcCaDem is Phụ cấp ca đêm (mỗi ca)
        val pcCaDemPr = calculateAllowanceValue("pcCaDem", config.pcCaDem, config.getCalcTypeFor("pcCaDem"), totalWorkDays, comCaCount, comOtCount, nightShiftsCount, scheduledDaysSoFar, totalScheduledDaysInMonth)

        val phuCapTong = pcKyThuatPr + pcTrachNhiemPr + pcChucVuPr + pcHieuSuatPr + 
                pcSanPhamPr + pcComCaPr + pcComOtPr + pcNhaOPr + 
                pcDocHaiPr + pcDtDoanhThuPr + pcXangXePr + pcThamNienPr + 
                pcKhac1Pr + pcCaDemPr

        // Chuyên cần (Diligence)
        val accountedDates = activeMonthEntries
            .filter { e ->
                val isSundayEntry = e.dayType == "SUNDAY" || isSunday(e.date)
                !isSundayEntry && (e.rawCheckIn != null || isLeaveType(e.dayType))
            }
            .map { normalizeToYmd(it.date) }
            .toSet()
        val unworkedHolidaySet = holidayDatesInMonth
            .map { normalizeToYmd(it) }
            .filter { d ->
                !workedHolidayDates.contains(d) &&
                    !isSunday(d) &&
                    (normEarliestDate == null || d >= normEarliestDate) &&
                    (!isCurrentSelectedMonth || d <= normTodayStr)
            }
            .toSet()
        val accountedScheduledCount = (accountedDates + unworkedHolidaySet).size
        val unloggedAbsent = scheduledDaysSoFar > 0 && accountedScheduledCount < scheduledDaysSoFar

        val chuyenCanBase = if (config.isThuViec) {
            calculateAllowanceValue(
                "tienChuyenCanGoc",
                config.tienChuyenCanGoc,
                "MONTHLY_PRO_RATED",
                totalWorkDays,
                comCaCount,
                comOtCount,
                nightShiftsCount,
                scheduledDaysSoFar,
                totalScheduledDaysInMonth
            )
        } else {
            calculateAllowanceValue(
                "tienChuyenCanGoc",
                config.tienChuyenCanGoc,
                config.getCalcTypeFor("tienChuyenCanGoc"),
                totalWorkDays,
                comCaCount,
                comOtCount,
                nightShiftsCount,
                scheduledDaysSoFar,
                totalScheduledDaysInMonth
            )
        }

        val chuyenCanPenalty = when {
            config.tienChuyenCanGoc <= 0.0 -> 0.0
            unloggedAbsent || unauthorizedLeaveDays >= 1 -> chuyenCanBase
            config.isThuViec && (personalLeaveDays >= 1 || totalLateEarlyMinutes >= 30 || forgotPunchCount > 3) -> chuyenCanBase
            personalLeaveDays >= 2 -> chuyenCanBase
            else -> {
                var penalty = 0.0
                if (personalLeaveDays == 1) penalty += 150000.0
                if (forgotPunchCount > 3) penalty += (forgotPunchCount - 3) * 10000.0
                if (totalLateEarlyMinutes >= 30) penalty += 30000.0
                penalty.coerceAtMost(chuyenCanBase)
            }
        }
        val chuyenCanValue = (chuyenCanBase - chuyenCanPenalty).coerceAtLeast(0.0)

        // Deductions
        val tieuBaoHiem = Math.round(config.luongDongBaoHiem * (config.tiLeDongBaoHiem / 100.0)).toDouble()
        val doanPhi = config.doanPhiCongDoan
        val tienKhauTruNghi = 0.0

        // 8. Calculate Monthly Salary
        val lcbWorkDays = totalWorkDays.coerceAtMost(totalScheduledDaysInMonth.toDouble())
        val baseBasicSalary = Math.round(lcbWorkDays * dailySalary).toDouble()

        val roundedOtDay = Math.round(otDayPay).toDouble()
        val roundedOtLePay = Math.round(otLePay).toDouble()
        val roundedOtNight = Math.round(otNightPay).toDouble()
        val roundedSundayPay = Math.round(sundayPay).toDouble()
        val roundedCongCaDemPay = Math.round(congCaDemPay).toDouble()

        val grossAdditions = baseBasicSalary + roundedCongCaDemPay + roundedOtDay + roundedOtLePay + roundedOtNight + roundedSundayPay + phuCapTong + chuyenCanValue
        val tienThueTncn = if (config.isThuViec) Math.round(grossAdditions * 0.10).toDouble() else 0.0
        val totalDeductions = tieuBaoHiem + doanPhi + tienKhauTruNghi + tamUng + tienThueTncn
        val luongThucNhan = Math.round(grossAdditions - totalDeductions).coerceAtLeast(0L).toDouble()

        return SalarySummary(
            workingDays = totalWorkDays,
            standardHours = totalStandardHours,
            otDayHours = totalOtDayHours,
            otNightHours = totalOtNightHours,
            tienOtNgay = roundedOtDay,
            tienOtDem = roundedOtNight,
            tongTienCom = pcComCaPr + pcComOtPr,
            phuCap = phuCapTong,
            phuCapXangXe = pcXangXePr,
            phuCapDienThoai = pcDtDoanhThuPr,
            phuCapNhaO = pcNhaOPr,
            phuCapChuyenCan = chuyenCanValue,
            thuong = 0.0,
            tienBh = tieuBaoHiem,
            doanPhi = doanPhi,
            tienKhauTruNghi = tienKhauTruNghi,
            tamUng = tamUng,
            luongThucNhan = luongThucNhan,
            baseBasicSalary = baseBasicSalary,
            expectedWorkDays = totalScheduledDaysInMonth,
            standardWorkDays = totalScheduledDaysInMonth,
            scheduledDaysSoFar = scheduledDaysSoFar,
            isCurrentMonth = isCurrentSelectedMonth,
            
            pcKyThuatVal = pcKyThuatPr,
            pcTrachNhiemVal = pcTrachNhiemPr,
            pcChucVuVal = pcChucVuPr,
            pcHieuSuatVal = pcHieuSuatPr,
            pcSanPhamVal = pcSanPhamPr,
            pcComCaVal = pcComCaPr,
            pcComOtVal = pcComOtPr,
            pcNhaOVal = pcNhaOPr,
            pcDocHaiVal = pcDocHaiPr,
            pcDtDoanhThuVal = pcDtDoanhThuPr,
            pcXangXeVal = pcXangXePr,
            pcThamNienVal = pcThamNienPr,
            pcKhac1Val = pcKhac1Pr,
            pcKhacVal = pcCaDemPr,
            pcCaDemVal = pcCaDemPr,
            caDemCount = nightShiftsCount,
            
            tienChuNhat = roundedSundayPay,
            tienChuNhatNgay = Math.round(sundayDayPay).toDouble(),
            tienChuNhatDem = Math.round(sundayNightPay).toDouble(),
            chuNhatHours = totalSundayHours,
            chuNhatDayHours = totalSundayDayHours,
            chuNhatNightHours = totalSundayNightHours,
            otLeHours = totalOtLeHours,
            tienOtLe = roundedOtLePay,
            actualPresenceDays = actualPresenceDaysCount,
            actualStandardWorkingDays = actualStandardWorkingDaysCount,
            tienThueTncn = tienThueTncn,
            tienPhatChuyenCan = chuyenCanPenalty,
            forgotPunchCount = forgotPunchCount,
            totalLateEarlyMinutes = totalLateEarlyMinutes,
            congCaDemHours = totalCongCaDemHours,
            tienCongCaDem = roundedCongCaDemPay
        )
    }

    // Static compatibility methods for holiday/sunday detection
    private val LUNAR_HOLIDAY_EXACT_MAP = mapOf(
        // 2023
        "20/01/2023" to "29 Tết Nguyên Đán",
        "21/01/2023" to "30 Tết (Giao Thừa)",
        "22/01/2023" to "Mùng 1 Tết Nguyên Đán",
        "23/01/2023" to "Mùng 2 Tết Nguyên Đán",
        "24/01/2023" to "Mùng 3 Tết Nguyên Đán",
        "25/01/2023" to "Mùng 4 Tết Nguyên Đán",
        "26/01/2023" to "Mùng 5 Tết Nguyên Đán",
        "29/04/2023" to "Giỗ Tổ Hùng Vương (10/3 ÂL)",
        // 2024
        "08/02/2024" to "29 Tết Nguyên Đán",
        "09/02/2024" to "30 Tết (Giao Thừa)",
        "10/02/2024" to "Mùng 1 Tết Nguyên Đán",
        "11/02/2024" to "Mùng 2 Tết Nguyên Đán",
        "12/02/2024" to "Mùng 3 Tết Nguyên Đán",
        "13/02/2024" to "Mùng 4 Tết Nguyên Đán",
        "14/02/2024" to "Mùng 5 Tết Nguyên Đán",
        "18/04/2024" to "Giỗ Tổ Hùng Vương (10/3 ÂL)",
        // 2025
        "27/01/2025" to "28 Tết Nguyên Đán",
        "28/01/2025" to "29 Tết (Giao Thừa)",
        "29/01/2025" to "Mùng 1 Tết Nguyên Đán",
        "30/01/2025" to "Mùng 2 Tết Nguyên Đán",
        "31/01/2025" to "Mùng 3 Tết Nguyên Đán",
        "01/02/2025" to "Mùng 4 Tết Nguyên Đán",
        "02/02/2025" to "Mùng 5 Tết Nguyên Đán",
        "07/04/2025" to "Giỗ Tổ Hùng Vương (10/3 ÂL)",
        // 2026
        "15/02/2026" to "28 Tết Nguyên Đán",
        "16/02/2026" to "29 Tết (Giao Thừa)",
        "17/02/2026" to "Mùng 1 Tết Nguyên Đán",
        "18/02/2026" to "Mùng 2 Tết Nguyên Đán",
        "19/02/2026" to "Mùng 3 Tết Nguyên Đán",
        "20/02/2026" to "Mùng 4 Tết Nguyên Đán",
        "21/02/2026" to "Mùng 5 Tết Nguyên Đán",
        "26/04/2026" to "Giỗ Tổ Hùng Vương (10/3 ÂL)",
        // 2027
        "05/02/2027" to "29 Tết Nguyên Đán",
        "06/02/2027" to "30 Tết (Giao Thừa)",
        "07/02/2027" to "Mùng 1 Tết Nguyên Đán",
        "08/02/2027" to "Mùng 2 Tết Nguyên Đán",
        "09/02/2027" to "Mùng 3 Tết Nguyên Đán",
        "10/02/2027" to "Mùng 4 Tết Nguyên Đán",
        "11/02/2027" to "Mùng 5 Tết Nguyên Đán",
        "16/04/2027" to "Giỗ Tổ Hùng Vương (10/3 ÂL)",
        // 2028
        "25/01/2028" to "29 Tết Nguyên Đán",
        "26/01/2028" to "30 Tết (Giao Thừa)",
        "27/01/2028" to "Mùng 1 Tết Nguyên Đán",
        "28/01/2028" to "Mùng 2 Tết Nguyên Đán",
        "29/01/2028" to "Mùng 3 Tết Nguyên Đán",
        "30/01/2028" to "Mùng 4 Tết Nguyên Đán",
        "31/01/2028" to "Mùng 5 Tết Nguyên Đán",
        "04/04/2028" to "Giỗ Tổ Hùng Vương (10/3 ÂL)",
        // 2029
        "12/02/2029" to "29 Tết (Giao Thừa)",
        "13/02/2029" to "Mùng 1 Tết Nguyên Đán",
        "14/02/2029" to "Mùng 2 Tết Nguyên Đán",
        "15/02/2029" to "Mùng 3 Tết Nguyên Đán",
        "16/02/2029" to "Mùng 4 Tết Nguyên Đán",
        "17/02/2029" to "Mùng 5 Tết Nguyên Đán",
        "23/04/2029" to "Giỗ Tổ Hùng Vương (10/3 ÂL)",
        // 2030
        "02/02/2030" to "29 Tết (Giao Thừa)",
        "03/02/2030" to "Mùng 1 Tết Nguyên Đán",
        "04/02/2030" to "Mùng 2 Tết Nguyên Đán",
        "05/02/2030" to "Mùng 3 Tết Nguyên Đán",
        "06/02/2030" to "Mùng 4 Tết Nguyên Đán",
        "07/02/2030" to "Mùng 5 Tết Nguyên Đán",
        "12/04/2030" to "Giỗ Tổ Hùng Vương (10/3 ÂL)"
    )

    fun getHolidayName(dateString: String): String? {
        val s = dateString.trim()
        val d: Int
        val m: Int
        val y: Int
        try {
            if (s.contains("/")) {
                val parts = s.split("/")
                if (parts.size != 3) return null
                d = parts[0].toIntOrNull() ?: return null
                m = parts[1].toIntOrNull() ?: return null
                y = parts[2].toIntOrNull() ?: return null
            } else if (s.contains("-")) {
                val parts = s.split("-")
                if (parts.size != 3) return null
                y = parts[0].toIntOrNull() ?: return null
                m = parts[1].toIntOrNull() ?: return null
                d = parts[2].toIntOrNull() ?: return null
            } else {
                return null
            }
        } catch (e: Exception) {
            return null
        }

        val md = String.format(Locale.US, "%02d/%02d", d, m)
        val dmy = String.format(Locale.US, "%02d/%02d/%04d", d, m, y)

        // 1. Check fixed Solar Holidays (Chỉ các ngày lễ chính thức)
        when (md) {
            "01/01" -> return "Tết Dương Lịch"
            "30/04" -> return "Giải Phóng Miền Nam"
            "01/05" -> return "Quốc Tế Lao Động"
            "02/09" -> return "Quốc Khánh (2/9)"
        }

        // 2. Check Vietnamese Lunar Holidays (Tết Âm Lịch & Giỗ Tổ Hùng Vương)
        return LUNAR_HOLIDAY_EXACT_MAP[dmy]
    }

    fun isHoliday(dateString: String): Boolean {
        return getHolidayName(dateString) != null
    }

    /**
     * Checks if a date is within a flexible holiday window (e.g. adjacent to 2/9, 30/4, 1/5, Tet, etc.)
     * allowing companies with different holiday schedules to select "Nghỉ lễ có lương" or "Lễ có lương".
     */
    fun isNearHolidayWindow(dateString: String, daysRange: Int = 2): Boolean {
        if (isHoliday(dateString)) return true
        return try {
            val s = dateString.trim()
            val d: Int
            val m: Int
            val y: Int
            if (s.contains("/")) {
                val parts = s.split("/")
                if (parts.size != 3) return false
                d = parts[0].toIntOrNull() ?: return false
                m = parts[1].toIntOrNull() ?: return false
                y = parts[2].toIntOrNull() ?: return false
            } else if (s.contains("-")) {
                val parts = s.split("-")
                if (parts.size != 3) return false
                y = parts[0].toIntOrNull() ?: return false
                m = parts[1].toIntOrNull() ?: return false
                d = parts[2].toIntOrNull() ?: return false
            } else {
                return false
            }
            val cal = threadLocalCal.get() ?: Calendar.getInstance()
            cal.set(y, m - 1, d)
            for (offset in -daysRange..daysRange) {
                if (offset == 0) continue
                cal.set(y, m - 1, d + offset)
                val checkStr = String.format(
                    Locale.US, "%02d/%02d/%04d",
                    cal.get(Calendar.DAY_OF_MONTH),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.YEAR)
                )
                if (isHoliday(checkStr)) {
                    return true
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    fun isSunday(year: Int, month: Int, day: Int): Boolean {
        if (month !in 1..12 || day !in 1..31) return false
        val t = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)
        val yAdj = if (month < 3) year - 1 else year
        val dow = (yAdj + yAdj / 4 - yAdj / 100 + yAdj / 400 + t[month - 1] + day) % 7
        return dow == 0
    }

    fun isSunday(dateString: String): Boolean {
        val s = dateString.trim()
        return try {
            if (s.contains("-")) {
                val parts = s.split("-")
                if (parts.size == 3) {
                    val y = parts[0].toIntOrNull() ?: return false
                    val m = parts[1].toIntOrNull() ?: return false
                    val d = parts[2].toIntOrNull() ?: return false
                    isSunday(y, m, d)
                } else false
            } else if (s.contains("/")) {
                val parts = s.split("/")
                if (parts.size == 3) {
                    val d = parts[0].toIntOrNull() ?: return false
                    val m = parts[1].toIntOrNull() ?: return false
                    val y = parts[2].toIntOrNull() ?: return false
                    isSunday(y, m, d)
                } else false
            } else false
        } catch (e: Exception) {
            false
        }
    }

    fun isNightShift(clockInTime: Long, clockOutTime: Long?): Boolean {
        val outTime = clockOutTime ?: System.currentTimeMillis()
        val calIn = Calendar.getInstance().apply { timeInMillis = clockInTime }
        val startHour = calIn.get(Calendar.HOUR_OF_DAY)
        if (startHour >= 18 || startHour <= 5) return true

        val calOut = Calendar.getInstance().apply { timeInMillis = outTime }
        val endHour = calOut.get(Calendar.HOUR_OF_DAY)
        if (endHour >= 22 || endHour <= 7) return true

        return false
    }

    fun getDayTypeLabel(dateString: String): String {
        return when {
            isHoliday(dateString) -> "NGÀY LỄ"
            isSunday(dateString) -> "CHỦ NHẬT"
            else -> "NGÀY THƯỜNG"
        }
    }

    fun getRoundedTime(timeMillis: Long, isClockIn: Boolean): Long {
        return timeMillis
    }

    fun calculatePIT(taxableIncome: Double): Double {
        if (taxableIncome <= 0) return 0.0
        return when {
            taxableIncome <= 5000000 -> taxableIncome * 0.05
            taxableIncome <= 10000000 -> taxableIncome * 0.10 - 250000
            taxableIncome <= 18000000 -> taxableIncome * 0.15 - 750000
            taxableIncome <= 32000000 -> taxableIncome * 0.20 - 1650000
            taxableIncome <= 52000000 -> taxableIncome * 0.25 - 3250000
            taxableIncome <= 80000000 -> taxableIncome * 0.30 - 5850000
            else -> taxableIncome * 0.35 - 9850000
        }
    }
}
