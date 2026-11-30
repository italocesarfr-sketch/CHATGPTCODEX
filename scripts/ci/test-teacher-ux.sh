#!/usr/bin/env bash
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${CI:-}" == true ]]
[[ "$(adb get-serialno)" == emulator-* && "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
[[ "$(adb emu avd name | head -1 | tr -d '\r')" == "noctua_teacher_ux_${GITHUB_RUN_ID}_${GITHUB_RUN_ATTEMPT}" ]]
mkdir -p build/teacher-ux
collect() {
  adb exec-out run-as br.com.diariodeclasse tar -cf - files/teacher-ux-screenshots > build/teacher-ux/screenshots.tar || true
  adb exec-out run-as br.com.diariodeclasse cat files/teacher-ux-grade-reopen.txt > build/teacher-ux/grade-reopen.txt || true
  adb exec-out run-as br.com.diariodeclasse cat files/teacher-ux-progress.txt > build/teacher-ux/progress.txt || true
  adb exec-out run-as br.com.diariodeclasse cat files/teacher-ux-progress-native.txt > build/teacher-ux/progress-native.txt || true
  adb shell uiautomator dump /sdcard/teacher-ux.xml > /dev/null || true
  adb pull /sdcard/teacher-ux.xml build/teacher-ux/final-ui.xml > /dev/null || true
  adb shell dumpsys input_method > build/teacher-ux/input-method.txt || true
  adb shell dumpsys activity activities > build/teacher-ux/activity.txt || true
}
trap collect EXIT
# A fresh, uniquely named CI AVD only. No remote sessions or requests.
adb shell svc wifi disable
adb shell svc data disable
adb shell settings put secure show_ime_with_hard_keyboard 1
adb install app/build/outputs/apk/debug/app-debug.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
proof() {
  local name="$1" classes="$2" expected="$3"
  adb shell am instrument -w -r -e class "$classes" br.com.diariodeclasse.test/br.com.diariodeclasse.AuthTestRunner > "build/teacher-ux/$name.txt"
  python3 scripts/check-instrumentation.py "build/teacher-ux/$name.txt"
  python3 - "build/teacher-ux/$name.txt" "$expected" <<'PY'
from pathlib import Path
import re,sys
s=Path(sys.argv[1]).read_text();n=int(sys.argv[2])
m=re.search(r'OK \((\d+) tests?\)',s)
assert m and int(m[1])==n and s.count('INSTRUMENTATION_STATUS_CODE: 0\n')==n
PY
}
proof native-filter br.com.diariodeclasse.TeacherKeyboardNativeTest#filteredAlphabeticalOrderUsesIdsAndTheLastVisibleStudentFinishes 1
proof native-keyboard br.com.diariodeclasse.TeacherKeyboardNativeTest#thirtySixStudentsAdvanceWithImeScrollAndKeyboardWithoutDuplicateWrites 1
proof navigation br.com.diariodeclasse.CalendarMonthNavigationTest,br.com.diariodeclasse.TeacherGradeNavigationUiTest 12
proof regressions br.com.diariodeclasse.AttendanceMonthlyInstrumentedTest,br.com.diariodeclasse.PromptTwoRoomInstrumentedTest,br.com.diariodeclasse.AcademicAuxiliaryCaptureTest,br.com.diariodeclasse.ExportLayoutInstrumentedTest,br.com.diariodeclasse.PromptTwoUiInstrumentedTest#attendanceXlsxPreviewPickerCancelAndShareLeaveAllSchoolDataUnchanged,br.com.diariodeclasse.ExportLifecycleUiInstrumentedTest#everyExistingModelHasDirectActionsAndPreviewIsOptionalAndReadOnly,br.com.diariodeclasse.ExportLifecycleUiInstrumentedTest#directTermSelectionChangesCopyAndPreviewButNotReportsAndReentryInheritsReports,br.com.diariodeclasse.ExportLifecycleUiInstrumentedTest#allFourTermsAndWholeYearAreRealAndScopedToEachModel,br.com.diariodeclasse.ActivityCopiesUiTest#gradeSearchSortAndInvalidDraftSurviveFilteringAndRecreation 20
adb exec-out run-as br.com.diariodeclasse cat files/phase35-monthly.xlsx > build/teacher-ux/android-monthly.xlsx
python3 scripts/validate-monthly-attendance.py --android build/teacher-ux/android-monthly.xlsx
