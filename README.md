New Internationalist magazine Android app
=========================================

New Internationalist Magazine for Android devices.

![New Internationalist Magazine for Android.](https://nirailsapp.s3.amazonaws.com/uploads/android-devices-880px.jpg)

Read about it at [digital.newint.com.au/android](https://digital.newint.com.au/android)

## Building

Gradle requires a local JetBrains JDK 25, as bundled with Android Studio.
The daemon version is configured in `gradle/gradle-daemon-jvm.properties`.
For terminal builds on macOS, select the bundled runtime explicitly:

```sh
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew assembleDebug
```

On other systems, set `JAVA_HOME` to your JetBrains JDK 25 installation.

## Features
* Read New Internationalist magazines on Android devices.
* Download full magazines for off-line reading.
* Any articles you read are automatically downloaded to your device.
* Receive push notifications of new issues as they are published.
* Zoom any of the large format images for full-screen viewing.
* Native selectable article text so you can share your favourite section with friends, and use the built in thesaurus and dictionary.
* Guest passes are automatically created when you share an article on Facebook, Twitter or Email, so even if your friends aren’t subscribers, they can read the article you share with them on-line.
* Search the complete archive, even when you’re off-line.
* Select articles by theme, topic or category.
* Buy a single issue that you are interested in, or save by purchasing a 12 month subscription.
* If you have an existing [digital.newint.com.au](https://digital.newint.com.au) subscription, simply login with those details to get complete access to the Android version.

## Google Play store
* Download the New Internationalist magazine app for Android from: [play.google.com](https://play.google.com/store/apps/details?id=au.com.newint.newinternationalist).

## iOS App

* See the iOS repository: [github.com/sighmon/NI-ipad](https://github.com/sighmon/NI-ipad)
* The Android app will be feature complete with the iOS app - see a video walkthrough and how-to here: [newint.com.au/blog/ipad-and-iphone-app](http://www.newint.com.au/blog/ipad-and-iphone-app/)

## Backend
* Magazine data is read via JSON from our Ruby on Rails backend.
* See the GitHub project for the backend here: [github.com/sighmon/NI](https://github.com/sighmon/NI)

## Software License

New Internationalist magazine digital edition.

Copyright © 2015 New Internationalist Australia.

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU General Public License for more details.

You should have received a copy of the GNU General Public License along with this program.  If not, see <http://www.gnu.org/licenses/>.

## Magazine content

Copyright © 1973-2015 New Internationalist. Except where otherwise noted, content is licensed under Creative Commons. <http://creativecommons.org/licenses/by-nc-nd/3.0/>

Except where otherwise noted, images are © the attributed photographer/illustrator or representative agency.