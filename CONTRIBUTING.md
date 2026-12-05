## ADBugger - Contributing Guide

This guide outlines how you can contribute to the ADBugger project on GitHub. 

**We welcome contributions from all developers!**

**Getting Started**

* **Fork the repository:** Click the "Fork" button on the ADBugger GitHub repository to create your own copy.
* **Clone your fork:** Clone your forked repository to your local machine.
* **Create a branch:**  Create a new branch for your feature or bug fix. 
* **Commit your changes:**  Make changes to the code and commit them to your local branch. 
* **Push your changes:**  Push your commits to your forked repository on GitHub.

**Making a Pull Request**

1. **Open a Pull Request:**  Once you've pushed your changes to your forked repository, navigate to your fork on GitHub and click on "Pull requests" then "New pull request".
2. **Fill out the pull request form:**  Provide a clear and descriptive title for your pull request and a detailed description of the changes you've made. 
3. **Request a review:**  Once you're satisfied with your pull request, request a review from the project maintainer (Alexey Korolev).

**Build and Test**

* Run the app with `./gradlew run` and build with `./gradlew build` before opening a pull request.
* Run the unit tests with `./gradlew test`. The coverage report is written to `build/reports/jacoco/test/html/index.html`. Add tests for new logic outside `src/main/kotlin/ui/`.
* Dependency versions live in `gradle/libs.versions.toml` (libraries) and `gradle.properties` (Kotlin, Compose).

**UI Changes**

* Use the shared theme tokens in `src/main/kotlin/ui/theme/` (`MyColors`, `Dimensions`, `Motion`) instead of hardcoded colors, sizes or durations.
* Reuse widgets from `src/main/kotlin/ui/widgets/` before adding new ones.
* Include screenshots in the pull request, and update `docs/screenshots/` if the change affects them. Use placeholder data (for example `com.example.app`) in screenshots.

**Coding Style**

* It's helpful to follow consistent coding conventions to improve code readability and maintainability. 

**Additional Notes**

* **Communication:**  Feel free to reach out to Alexey Korolev (the project maintainer) if you have any questions or need help with contributing.
* **License:**  Make sure your code contributions adhere to the project's license (if one exists).

**Thank you for your interest in contributing to ADBugger!**
