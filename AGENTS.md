# One App design and motion

This app uses Kotlin and Jetpack Compose. Use the app’s own visual system for prominent controls and screen layouts. Keep Android navigation, accessibility, and keyboard behavior native. Use built-in components where they provide useful behavior, such as modal sheets and alerts.

- Use commerce-style information hierarchy for the library. Keep search easy to reach, group files with horizontal category filters, and show document previews and useful file actions. Use the app’s own colors and identity.
- Use bundled Manrope for headings and DM Sans for reading. Prefer distinct type weights and generous spacing. Check dark mode, larger font sizes, talkback labels, and keyboard focus.
- Use restrained motion that helps people follow their actions. Favor short fades and slides for screen states, spring motion for local selection and feedback, and continuity between document cards and details where it fits. Honor Android’s animation scale. Avoid motion that blocks reading, input, or access to actions.
- Magic UI and Mobbin can supply design references. Boxicons can supply licensed icon or motion assets. Adapt useful patterns into Compose and keep React and CSS examples out of the Android runtime.
- Use Playwright to verify browser-based references and prototypes. Verify Android UI on an emulator or device with screenshots or recordings and targeted Compose tests. Check both ends of key transitions and test with the keyboard open. Use sample documents and keep real file contents and passwords out of screenshots and logs.


- Use theme-aware glass surfaces for new screens. Reuse the Studio backdrop, glass fill and rim, panels, and dock instead of defining one-off effects. Keep text contrast readable in both themes and keep document contents, input fields, and sensitive surfaces clear. Use layered gradients and restrained highlights so the style works across Android versions.
- Keep the private gallery separate from the indexed library. Use Android authentication and private encrypted storage for copies, clear the open session when the app loses focus, and check security-sensitive changes with JVM and emulator tests.

- Apply the [Android growth and reliability skill](.cursor/skills/android-growth-reliability/SKILL.md) on every app iteration. Use the shared tracking and non-fatal reporting interfaces, run the relevant regression tests, and verify UI changes on the user's existing emulator.

- Keep deferred work in [TODO.md](TODO.md). Update existing entries when their scope or status changes.
