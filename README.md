# JetBrains Plugin

Built 2026-11-25 to be listed on the JetBrains Marketplace
(https://plugins.jetbrains.com, DR4 90). Vendor and plugin homepage links on
JetBrains Marketplace render clean external links.

- Source: `integrations/jetbrains` (pure Java 17 + standard IntelliJ Platform
  OpenAPI, zero third-party dependencies).
- Download: `public/downloads/saascity-jetbrains-<version>.zip` (wrapping
  `saascity-jetbrains/lib/saascity-jetbrains-<version>.jar`), served at
  https://saascity.io/downloads/saascity-jetbrains-1.0.0.zip.
- Public page (plugin documentation and support URL):
  https://saascity.io/integrations/jetbrains (`src/app/[lang]/integrations/jetbrains/page.tsx`).

## What it does

Compatible with all IntelliJ Platform IDEs `2023.2+` (`since-build="232"`, no
`until-build` cap, `<depends>com.intellij.modules.platform</depends>`): IntelliJ
IDEA, WebStorm, PyCharm, PhpStorm, GoLand, RustRover, RubyMine, Rider, and
Android Studio.

Adds **Tools -> SaaSCity** (`SaaSCity.ToolsMenu`):

- **Check Launch Readiness...** (`io.saascity.jetbrains.CheckLaunchReadinessAction`):
  auto-detects `"homepage"` from `<projectBasePath>/package.json`, prompts for
  the URL, calls `POST https://saascity.io/api/mcp` (`check_launch_readiness`)
  on a background `Task.Backgroundable` via `java.net.http.HttpClient`, and
  opens `ReportDialog` on the EDT with a 0–100 HTML summary, one-click Markdown
  copy, and full browser preview (`BrowserUtil.browse`).
- **Recommend Launch Directories...** (`io.saascity.jetbrains.RecommendDirectoriesAction`):
  prompts for category (`saas`, `ai`, `devtools`, `any`) and free-only filter,
  calls MCP `recommend_launch_directories`, and displays curated directories
  with Ahrefs DR, `dofollow`/`nofollow`, pricing, and human verdicts.
- **Check My SaaSCity Listings...** (`io.saascity.jetbrains.ViewListingsAction`):
  takes an optional Maker API key (`scm_live_...`), queries
  `GET https://saascity.io/api/maker/v1/listings` with `X-Api-Key`, and renders
  live listing state, upvotes, points, launch week, and link type.
- **Open SaaSCity Directory** (`io.saascity.jetbrains.OpenSaasCityAction`):
  opens `https://saascity.io`.

Uses only stable public IntelliJ OpenAPI classes (`AnAction`, `AnActionEvent`,
`ActionUpdateThread.BGT`, `DumbAware`, `Project`, `ProgressManager`,
`Task.Backgroundable`, `ProgressIndicator`, `Messages`, `BrowserUtil`) — zero
internal `@ApiStatus.Internal` APIs. `META-INF/pluginIcon.svg` and
`META-INF/pluginIcon_dark.svg` are 40x40 vector icons extracted from
`public/n1logo.svg` per JetBrains Marketplace icon validation rules.

## Testing & Building

Requires JDK 17+ (`javac` and `jar`):

```sh
cd integrations/jetbrains
./build.sh
unzip -l ../../public/downloads/saascity-jetbrains-1.0.0.zip
```

`build.sh` compiles the plugin with `--release 17`, runs the `SaasCityClient --self-test`
suite on JSON parsing and HTML/Markdown report rendering, and writes the
Marketplace-ready ZIP to `public/downloads/saascity-jetbrains-1.0.0.zip`.

If JDK 17 is not installed locally, build with Docker:

```sh
docker run --rm -v "$PWD":/w -w /w/integrations/jetbrains eclipse-temurin:17-jdk \
  sh -c 'apt-get update && apt-get install -y zip && ./build.sh'
```

## Releasing

1. Update code, bump `<version>` and `<change-notes>` in
   `integrations/jetbrains/src/main/resources/META-INF/plugin.xml`, bump
   `VERSION` in `integrations/jetbrains/build.sh`, and update `VERSION` +
   changelog in `src/app/[lang]/integrations/jetbrains/page.tsx`.
2. Run `./integrations/jetbrains/build.sh`.
3. Deploy `saascity.io` so `https://saascity.io/integrations/jetbrains` is live.
4. Sign in at https://plugins.jetbrains.com/plugin/add and upload
   `public/downloads/saascity-jetbrains-X.Y.Z.zip`.

## Marketplace listing copy

- Plugin Name: SaaSCity Launch Readiness
- Plugin ID: `io.saascity.jetbrains`
- Vendor: SaaSCity (`email="support@saascity.io"`, `url="https://saascity.io"`)
- Category / Tags: Web Development, Tools Integration, SEO / Startup Tools
- Pricing: Free (MIT License)
- Summary / Tagline: Audit your SaaS or AI homepage before launch, browse 1,600+ startup directories with Ahrefs DR, and track your live SaaSCity listings.
- Vendor URL (takes primary dofollow link): `https://saascity.io`
- Plugin Homepage / Documentation URL: `https://saascity.io/integrations/jetbrains`
- Issue Tracker / Support URL: `https://saascity.io/integrations/jetbrains#help`
- Source Code URL: `https://saascity.io/integrations/jetbrains`
- Download: `https://saascity.io/downloads/saascity-jetbrains-1.0.0.zip`
- Icon: `META-INF/pluginIcon.svg` + `META-INF/pluginIcon_dark.svg` (40x40 SVG)
- Compatible with: IntelliJ Platform `232+` (2023.2 and newer, all IDEs)
