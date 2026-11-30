#!/usr/bin/env bash
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${CI:-}" == true ]]
[[ "$(adb get-serialno)" == emulator-* && "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
[[ "$(adb emu avd name | head -1 | tr -d '\r')" == "noctua_attendance_monthly_${GITHUB_RUN_ID}_${GITHUB_RUN_ATTEMPT}" ]]
mkdir -p build/attendance-export
adb shell svc wifi disable
adb shell svc data disable
adb install app/build/outputs/apk/debug/app-debug.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
classes=br.com.diariodeclasse.AttendanceMonthlyInstrumentedTest,br.com.diariodeclasse.PromptTwoRoomInstrumentedTest,br.com.diariodeclasse.AcademicAuxiliaryCaptureTest,br.com.diariodeclasse.ExportLayoutInstrumentedTest,br.com.diariodeclasse.PromptTwoUiInstrumentedTest#attendanceXlsxPreviewPickerCancelAndShareLeaveAllSchoolDataUnchanged,br.com.diariodeclasse.ExportLifecycleUiInstrumentedTest#everyExistingModelHasDirectActionsAndPreviewIsOptionalAndReadOnly,br.com.diariodeclasse.ExportLifecycleUiInstrumentedTest#directTermSelectionChangesCopyAndPreviewButNotReportsAndReentryInheritsReports,br.com.diariodeclasse.ExportLifecycleUiInstrumentedTest#allFourTermsAndWholeYearAreRealAndScopedToEachModel
adb shell am instrument -w -r -e class "$classes" br.com.diariodeclasse.test/br.com.diariodeclasse.AuthTestRunner > build/attendance-export/android.txt
python3 scripts/check-instrumentation.py build/attendance-export/android.txt
python3 - <<'PY'
from pathlib import Path
s=Path('build/attendance-export/android.txt').read_text()
assert 'OK (19 tests)'in s and s.count('INSTRUMENTATION_STATUS_CODE: 0\n')==19
PY
adb exec-out run-as br.com.diariodeclasse cat files/phase35-monthly.xlsx > build/attendance-export/android-monthly.xlsx
python3 scripts/validate-monthly-attendance.py --android build/attendance-export/android-monthly.xlsx
