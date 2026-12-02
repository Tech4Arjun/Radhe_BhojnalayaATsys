🍽️ Mess Attendance App

Offline Android Application for Mess & Hotel Meal Management

<p align="center">Developed by Tech4Arjun

Smart • Offline • Secure • QR-Based

</p>---

📌 Project Overview

Mess Attendance App is an offline Android application designed for public messes, bhojanalayas, restaurants, and hotels that provide monthly meal packages to customers.

The application allows owners and staff to manage customers, track meal attendance using personal QR codes, maintain payment records, manage monthly packages, and generate detailed reports.

Every customer receives a unique QR code. Staff can scan the QR code at the counter to verify package validity and record meal attendance.

All information is stored locally on a single Android device. No server, cloud database, or internet connection is required.

✨ Key Highlights

- 📱 Fully offline Android application.
- 🔐 Secure owner account with PIN protection.
- 📷 QR-based customer attendance.
- 🍛 Single and Double meal packages.
- 💰 Payment and pending amount management.
- 📅 Monthly package and renewal management.
- 🏖️ Absent days and expiry extension.
- 📊 Attendance reports and CSV exports.
- 💾 Complete JSON backup and restore.
- 🎨 Multiple themes and dark mode.
- ⚡ APK generation through GitHub Actions.
- 🗄️ Local Room database storage.

---

🚀 Features

1. Owner Account & Security

- Create an owner account with a name and PIN.
- Supports 4-digit and 6-digit PINs.
- SHA-256-based PIN verification.
- Secure login screen on subsequent launches.
- No PIN recovery mechanism.
- Crash logging for debugging.

2. Customer Management

- Add, edit, view, and manage customers.
- Store customer name and phone number.
- Select Veg or Non-veg preference.
- Assign Single or Double meal packages.
- Manage package start and expiry dates.
- Search customers by name or phone.
- Sort and filter customer records.
- Renew monthly packages.

3. QR Code Attendance

- Generate a unique QR code for every customer.
- Share customer QR cards as PNG images.
- Save QR cards to the device.
- Scan QR codes using the phone camera.
- Automatic customer and package verification.
- Prevent duplicate meal attendance.
- Manual attendance marking is also supported.

4. Meal Package Management

Package| Meals per day| Meal Codes
Single| 1| MEAL
Double| 2| MORNING, EVENING

Single Package: One meal can be recorded per day.

Double Package: Two meals can be recorded per day: Morning and Evening.

5. Monthly Package Management

- Default package duration: One calendar month.
- Automatic expiry date calculation.
- Manually editable expiry date.
- Active, Expiring Soon, Expired, and Not Started statuses.
- Extend expiry by adding absent days.
- Renew expired or active packages.
- Renewal automatically creates a new unpaid payment status.

Example:

If a package starts on 5 December:

- Start Date: 5 December
- Expiry Date: 4 January

6. Payment Management

Three payment statuses are supported:

Status| Description
UNPAID| Payment pending
CASH| Paid using cash
ONLINE| Paid online

Additional functionality:

- Record pending payment amounts.
- Update payment status.
- Automatically clear due amount when marked paid.
- Add multiple payment QR codes.
- Support PhonePe, Google Pay, and other payment QR images.
- Display payment QR codes when selecting online payment.
- Block attendance when payment is pending.

7. Reports & Analytics

- Daily attendance reports.
- Monthly attendance reports.
- Previous month reports.
- All-time reports.
- Custom date-range reports.
- Customer details table.
- Meal attendance history.
- Search, sorting, and filtering.
- Export current report.
- Export complete database.
- Export individual customer records.

8. CSV Export

Export reports in Excel-compatible CSV format.

Includes:

Customer Information

- Customer ID
- Name
- Phone
- Diet
- Meal Plan
- Start Date
- Expiry Date
- Absent Days
- Payment Status
- Amount Due
- Meals Taken

Meal History

- Date
- Time
- Customer Name
- Phone
- Meal Type
- Entry Type (QR Scan / Manual)

UTF-8 encoding with BOM is used for better Excel compatibility.

9. Backup & Restore

- Export all application data into one JSON file.
- Import previously exported backups.
- Backup customer information.
- Backup meal attendance history.
- Backup payment QR images using Base64.
- Preserve QR security key.
- Restore database records.
- Validate backup files before replacing existing data.

Backup filename example:

"Mess_Backup_2026-12-02.json"

10. Customization

- Light Mode
- Dark Mode
- System Default Mode
- Purple Theme
- Green Theme
- Blue Theme
- Orange Theme
- Teal Theme
- Pink Theme

Theme changes are applied instantly.

---

🛠️ Technology Stack

Technology| Version / Usage
Kotlin| 2.0.21
Jetpack Compose| BOM 2024.10.01
Material 3| UI Components
Room Database| 2.6.1
KSP| 2.0.21-1.0.28
CameraX| 1.3.4
ML Kit Barcode Scanning| 17.3.0
ZXing Core| 3.5.3
Android Gradle Plugin| 8.7.2
Gradle| 8.9
JDK| 17
Android SDK| Compile 35 / Target 35
Minimum Android| Android 8.0 (API 26)
Database| SQLite / Room
Backup| JSON
Security| SHA-256 / HMAC-SHA256
CI/CD| GitHub Actions

---

📂 Project Structure

MessAttendance/
│
├── .github/
│   └── workflows/
│       └── build.yml
│
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
│
└── app/
    ├── build.gradle.kts
    │
    └── src/main/
        ├── AndroidManifest.xml
        │
        ├── res/
        │   ├── xml/
        │   │   └── file_paths.xml
        │   ├── values/
        │   │   └── ic_colors.xml
        │   ├── drawable/
        │   │   └── ic_launcher_foreground.xml
        │   └── mipmap-anydpi-v26/
        │       ├── ic_launcher.xml
        │       └── ic_launcher_round.xml
        │
        └── java/com/tech4arjun/messattendance/
            │
            ├── MainActivity.kt
            ├── Db.kt
            ├── Logic.kt
            ├── Ui.kt
            ├── Backup.kt
            ├── Theme.kt
            ├── Components.kt
            ├── Filters.kt
            ├── PaymentScreen.kt
            ├── CustomerScreens.kt
            ├── ReportScreen.kt
            ├── ScanScreen.kt
            └── SettingsScreen.kt

---

🗄️ Database Structure

The application uses Room Database with the database name:

"mess.db"

Current database version: 3

Customer Table

Column| Type| Description
id| Long| Primary key
name| String| Customer name
phone| String| Phone number
diet| String| Veg / Non-veg
plan| String| SINGLE / DOUBLE
startDate| String| Package start date
endDate| String| Package expiry date
absentDays| Int| Total absent days
payStatus| String| UNPAID / CASH / ONLINE
dueAmount| Long| Pending payment
createdAt| Long| Creation timestamp

MealLog Table

Column| Type| Description
id| Long| Primary key
customerId| Long| Customer reference
meal| String| MEAL / MORNING / EVENING
date| String| Attendance date
time| Long| Attendance timestamp
manual| Boolean| Manual or QR entry

A unique database index prevents duplicate attendance for the same customer, meal, and date.

PayMethod Table

Column| Type| Description
id| Long| Primary key
label| String| Payment method name
path| String| Local image file path

---

🔐 QR Code Security

Each customer has a unique QR identity.

QR Text Format:

MESS:<id>:<signature>

The signature is generated using:

- HMAC-SHA256
- Customer ID
- Random UUID-based secret key
- First 6 bytes of the HMAC digest
- 12-character hexadecimal signature

QR validation checks the signature before accepting attendance.

The QR secret key is included in backups to maintain compatibility after restoring the application.

---

📋 Attendance Validation Rules

Every QR scan passes through the following checks:

1. Verify QR signature.
2. Check whether the customer exists.
3. Check whether the package has started.
4. Check whether the package has expired.
5. Check whether payment is pending.
6. Check whether the selected meal has already been recorded.

Condition| Result
Valid package and payment| ALLOWED
Invalid QR signature| DENIED
Customer not found| DENIED
Package not started| DENIED
Package expired| DENIED
Payment pending| DENIED
Meal already taken| DENIED

---

📱 Application Navigation

The application contains five main navigation options:

Screen| Function
Scan| Scan customer QR codes
Customers| Manage all customers
Add Customer (+)| Add new customers
Report| Attendance and payment reports
Settings| Backup, payment methods, and themes

Customer detail and add/edit pages open as full-screen pages without the bottom navigation bar.

---

⚙️ Build APK Using GitHub Actions

This project is designed to be developed without Android Studio.

The APK is generated automatically using GitHub Actions.

Step 1: Create a GitHub Repository

Create a new repository on GitHub.

Suggested repository name:

"MessAttendance"

Step 2: Upload Project Files

Create the exact folder structure shown above and add the project source code.

Do not change the package name:

com.tech4arjun.messattendance

Step 3: Commit and Push

Commit all files to the repository.

Step 4: Run GitHub Actions

1. Open your GitHub repository.
2. Navigate to the Actions tab.
3. Open the latest workflow run.
4. Wait for the build to complete.
5. Download the artifact named "app-debug".

Step 5: Install APK

Extract the downloaded artifact and install:

app-debug.apk

Important: Debug builds may use different signing keys. Installing a new debug build over an older installation may fail. Export your JSON backup before uninstalling the previous version.

---

📦 Android Requirements

Requirement| Minimum
Android Version| 8.0 Oreo
API Level| 26
Camera| Required for QR scanning
Storage| Local application storage
Internet| Not required
Server| Not required

---

💾 Data Storage

All application data remains on the device.

Storage| Purpose
Room Database| Customers, meals, payments
SharedPreferences| PIN, owner, QR secret, settings
App Files Directory| Payment QR images
Cache Directory| Temporary QR sharing images

No external server or cloud database is used.

---

🔄 Backup Compatibility

The application uses backup JSON version 1.

Important compatibility contracts:

- QR format: "MESS:<id>:<signature>"
- Room database schema: Version 3
- SharedPreferences keys must remain compatible.
- Backup JSON must preserve its existing field names.
- New database fields require Room migrations.
- Backup export and import must be updated when the schema changes.

Existing backup data should remain restorable after future updates.

---

🧪 Testing Status

The application has been built and tested on a real Android phone through multiple development iterations.

However:

- Automated unit tests have not been implemented.
- Database migration testing should be performed before future releases.
- Backup and restore should be tested before uninstalling or updating the application.
- Camera and QR functionality should be tested on the target device.

---

🔮 Future Improvements

Possible future enhancements:

- Permanent APK signing using GitHub Secrets.
- Automated unit and instrumentation tests.
- Multiple staff accounts with role-based access.
- Advanced revenue and expense reports.
- PDF report generation.
- Customer notification system.
- Optional cloud backup and synchronization.
- Multi-device support.

These are potential improvements, not currently implemented features.

---

👨‍💻 Developer

Tech4Arjun

Project: Mess Attendance App

Package: "com.tech4arjun.messattendance"

Application Label: "Radhe Bhojnalaya"

Platform: Android

Language: Kotlin

UI: Jetpack Compose

---

📄 License

Add your preferred open-source license before publishing this repository publicly.

If you intend to restrict redistribution or commercial use, choose an appropriate license and include its terms in a "LICENSE" file.

---

<p align="center">🍽️ Mess Attendance App

Simplifying Daily Meal Attendance and Mess Management.

Developed with ❤️ by Tech4Arjun

</p>
