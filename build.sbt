import just.semver.{Anh, Dsv, SemVer}
import SemVer.{Major, Minor, Patch}
import just.semver.AdditionalInfo.PreRelease
import kevinlee.sbt.SbtCommon.crossVersionProps
import sbtcrossproject.CrossProject
import extras.scala.io.syntax.color.*

ThisBuild / scalaVersion := props.ProjectScalaVersion
ThisBuild / organization := "io.kevinlee"
ThisBuild / organizationName := "Kevin's Code"
ThisBuild / crossScalaVersions := props.CrossScalaVersions

ThisBuild / developers := List(
  Developer(
    props.GitHubUsername,
    "Kevin Lee",
    "kevin.code@kevinlee.io",
    url(s"https://github.com/${props.GitHubUsername}"),
  )
)

ThisBuild / homepage := Some(url(s"https://github.com/${props.GitHubUsername}/${props.RepoName}"))
ThisBuild / scmInfo :=
  Some(
    ScmInfo(
      url(s"https://github.com/${props.GitHubUsername}/${props.RepoName}"),
      s"git@github.com:${props.GitHubUsername}/${props.RepoName}.git",
    )
  )
ThisBuild / licenses := props.licenses

ThisBuild / scalafixConfig := (
  if (scalaVersion.value.startsWith("3"))
    ((ThisBuild / baseDirectory).value / ".scalafix-scala3.conf").some
  else
    ((ThisBuild / baseDirectory).value / ".scalafix-scala2.conf").some
)

lazy val effectie = (project in file("."))
  .settings(
    name := props.RepoName,
    description := "Effect Docs",
  )
  .settings(noPublish)

lazy val docs = (project in file("docs-gen-tmp/docs"))
  .enablePlugins(MdocPlugin, DocusaurPlugin)
  .settings(
    name := "docs",
    mdocIn := file("docs/latest"),
    mdocOut := file("generated-docs/docs"),
    cleanFiles += ((ThisBuild / baseDirectory).value / "generated-docs" / "docs"),
    scalacOptions ~= (_.filterNot(props.isScala3IncompatibleScalacOption).filter(opt => opt != "-Xfatal-warnings")),
    libraryDependencies ++= {
      implicit val logger: Logger = sLog.value
      val latestTag               = docsTools.getTheLatestTaggedVersion(logger.error(_))
      List(
        "io.kevinlee" %% "effectie-cats-effect2" % latestTag,
        "io.kevinlee" %% "effectie-monix3"       % latestTag,
        libs.extrasCats.value,
        libs.extrasConcurrent.value,
      )
    },
    libraryDependencies := libraryDependenciesPostProcess(
      isScala3(scalaVersion.value),
      libraryDependencies.value,
    ),
    mdocVariables := {
      implicit val logger: Logger = sLog.value

      val latestVersion = docsTools.getTheLatestTaggedVersion(logger.error(_))
      docsTools.createMdocVariables(latestVersion)
    },
    docusaurDir := (ThisBuild / baseDirectory).value / "website",
    docusaurBuildDir := docusaurDir.value / "build",
    mdoc := {
      implicit val logger: Logger = sLog.value

      val latestVersion = docsTools.getTheLatestTaggedVersion(logger.error(_))

      val envVarCi = sys.env.get("CI")
      val ciResult = s"""sys.env.get("CI")=${envVarCi}"""
      envVarCi match {
        case Some("true") =>
          logger.info(
            s">> ${ciResult.yellow} so ${"run".green} `${"writeLatestVersion".blue}` and `${"writeVersionsArchived".blue}`."
          )
          val websiteDir = docusaurDir.value
          docsTools.writeLatestVersion(websiteDir, latestVersion)
          docsTools.writeVersionsArchived(websiteDir, latestVersion)
        case Some(_) | None =>
          logger.info(
            s">> ${ciResult.yellow} so it will ${"not run".red} `${"writeLatestVersion".cyan}` and `${"writeVersionsArchived".cyan}`."
          )
      }
      mdoc.evaluated
    },
  )
  .settings(noPublish)

lazy val docsCe3 = (project in file("docs-gen-tmp/docs-ce3"))
  .enablePlugins(MdocPlugin)
  .settings(
    name := "docsCe3",
    mdocIn := file("docs/latest-ce3"),
    mdocOut := file("generated-docs/docs"),
    cleanFiles += ((ThisBuild / baseDirectory).value / "generated-docs" / "docs" / "cats-effect3"),
    scalacOptions ~= (_.filterNot(props.isScala3IncompatibleScalacOption).filter(opt => opt != "-Xfatal-warnings")),
    libraryDependencies ++= {
      implicit val logger: Logger = sLog.value

      val latestTag = docsTools.getTheLatestTaggedVersion(logger.error(_))
      List(
        "org.typelevel" %% "cats-effect"           % "3.6.3",
        "io.kevinlee"   %% "effectie-cats-effect3" % latestTag,
        libs.extrasCats.value,
        libs.extrasConcurrent.value,
      )
    },
    libraryDependencies := libraryDependenciesPostProcess(
      isScala3(scalaVersion.value),
      libraryDependencies.value,
    ),
    mdocVariables := {
      implicit val logger: Logger = sLog.value

      val latestVersion = docsTools.getTheLatestTaggedVersion(logger.error(_))
      docsTools.createMdocVariables(latestVersion)
    },
  )
  .settings(noPublish)

lazy val docsV1 = (project in file("docs-gen-tmp/docs-v1"))
  .enablePlugins(MdocPlugin)
  .settings(
    name := "docsV1",
    mdocIn := file("docs/v1"),
    mdocOut := file("website/versioned_docs/version-v1/docs"),
    cleanFiles += ((ThisBuild / baseDirectory).value / "website" / "versioned_docs" / "version-v1"),
    scalacOptions ~= (_.filterNot(props.isScala3IncompatibleScalacOption).filter(opt => opt != "-Xfatal-warnings")),
    libraryDependencies ++= List(
      "io.kevinlee" %% "effectie-cats-effect"   % "1.16.0",
      "io.kevinlee" %% "effectie-monix"         % "1.16.0",
      "io.kevinlee" %% "effectie-scalaz-effect" % "1.16.0",
    ),
    libraryDependencies := libraryDependenciesPostProcess(
      isScala3(scalaVersion.value),
      libraryDependencies.value,
    ),
    mdocVariables := docsTools.createMdocVariables("1.16.0"),
  )
  .settings(noPublish)

lazy val docsTools = new {

  lazy val CmdRun = new {
    import sys.process._

    def runAndCapture(command: Seq[String]): (Int, String, String) = {
      val out      = new StringBuilder
      val err      = new StringBuilder
      val exitCode =
        Process(command).!(
          ProcessLogger(
            (o: String) => out.append(o).append('\n'),
            (e: String) => err.append(e).append('\n'),
          )
        )
      (exitCode, out.result().trim, err.result().trim)
    }

    def fail(prefix: String, step: String, command: Seq[String], out: String, err: String)(
      log: String => Unit
    ): Nothing = {
      val cmdString = command.mkString(" ")
      val details   =
        if (err.nonEmpty) err
        else if (out.nonEmpty) out
        else "(no output)"
      log(s">> [$prefix][$step] Command failed: `$cmdString`\n$details".red)
      throw new MessageOnlyException(s"$step failed: $cmdString\n$details")
    }
  }

  def getTheLatestTaggedVersion(logger: => String => Unit): String = {
    val (ghVersionExit, ghVersionOut, ghVersionErr) = CmdRun.runAndCapture(Seq("gh", "--version"))
    if (ghVersionExit != 0)
      CmdRun.fail(
        "getTheLatestTaggedVersion",
        "gh --version",
        Seq("gh", "--version"),
        ghVersionOut,
        ghVersionErr,
      )(logger)

    val (ghAuthExit, ghAuthOut, ghAuthErr) =
      CmdRun.runAndCapture(Seq("gh", "auth", "status", "-h", "github.com"))
    if (ghAuthExit != 0)
      CmdRun.fail(
        "getTheLatestTaggedVersion",
        "gh auth status",
        Seq("gh", "auth", "status", "-h", "github.com"),
        ghAuthOut,
        ghAuthErr,
      )(logger)

    val repo = s"${props.GitHubUsername}/${props.CodeRepoName}"

    val tagNameCmd =
      Seq("gh", "release", "view", "-R", repo, "--json", "tagName", "-q", ".tagName")

    val (tagExit, tagOut, tagErr) = CmdRun.runAndCapture(tagNameCmd)
    if (tagExit != 0)
      CmdRun.fail("getTheLatestTaggedVersion", "gh release view", tagNameCmd, tagOut, tagErr)(logger)

    val tagName = tagOut.trim
    if (tagName.isEmpty)
      CmdRun.fail(
        "getTheLatestTaggedVersion",
        "gh release view (empty tagName)",
        tagNameCmd,
        tagOut,
        tagErr,
      )(logger)

    if (!tagName.startsWith("v")) {
      logger(s">> [getTheLatestTaggedVersion] Expected tagName to start with 'v' but got: $tagName".red)
      throw new MessageOnlyException(s"Expected tagName to start with 'v' but got: $tagName")
    }

    val versionWithoutV = tagName.stripPrefix("v")
    SemVer.parse(versionWithoutV) match {
      case Right(v) => v.render
      case Left(parseError) =>
        logger(s">> [getTheLatestTaggedVersion] Invalid SemVer from tagName ($tagName): ${parseError.toString}".red)
        throw new MessageOnlyException(s"Invalid SemVer from tagName ($tagName): ${parseError.toString}")
    }
  }

  def writeLatestVersion(websiteDir: File, latestVersion: String)(implicit logger: Logger): Unit = {
    val latestVersionFile = websiteDir / "latestVersion.json"
    val latestVersionJson = raw"""{"version":"$latestVersion"}"""

    val websiteDirRelativePath =
      s"${latestVersionFile.getParentFile.getParentFile.getName.cyan}/${latestVersionFile.getParentFile.getName.yellow}"
    logger.info(
      s""">> Writing ${"the latest version".blue} to $websiteDirRelativePath/${latestVersionFile.getName.green}.
         |>> Content: ${latestVersionJson.blue}
         |""".stripMargin
    )
    IO.write(latestVersionFile, latestVersionJson)
  }

  def writeVersionsArchived(websiteDir: File, latestVersion: String)(implicit logger: Logger): Unit = {
    import sys.process._

    val (ghVersionExit, ghVersionOut, ghVersionErr) = CmdRun.runAndCapture(Seq("gh", "--version"))
    if (ghVersionExit != 0)
      CmdRun.fail("writeVersionsArchived", "gh --version", Seq("gh", "--version"), ghVersionOut, ghVersionErr)(
        logger.error(_)
      )

    val (ghAuthExit, ghAuthOut, ghAuthErr) =
      CmdRun.runAndCapture(Seq("gh", "auth", "status", "-h", "github.com"))
    if (ghAuthExit != 0)
      CmdRun.fail(
        "writeVersionsArchived",
        "gh auth status",
        Seq("gh", "auth", "status", "-h", "github.com"),
        ghAuthOut,
        ghAuthErr,
      )(logger.error(_))

    val repo = s"${props.GitHubUsername}/${props.CodeRepoName}"

    val ghTagsCmd =
      Seq(
        "gh",
        "api",
        "-H",
        "Accept: application/vnd.github+json",
        s"/repos/$repo/tags",
        "--paginate",
        "-q",
        ".[].name",
      )

    val (tagsExit, tagsOut, tagsErr) = CmdRun.runAndCapture(ghTagsCmd)
    if (tagsExit != 0)
      CmdRun.fail("writeVersionsArchived", "gh api tags", ghTagsCmd, tagsOut, tagsErr)(logger.error(_))

    val tags = tagsOut.trim
    if (tags.isEmpty)
      CmdRun.fail("writeVersionsArchived", "gh api tags (empty)", ghTagsCmd, tagsOut, tagsErr)(logger.error(_))

    val versions = tags
      .split("\n")
      .map(_.trim)
      .filter(t => t.nonEmpty && t.startsWith("v"))
      .map(_.stripPrefix("v"))
      .map(SemVer.parse)
      .collect { case Right(v) => v }
      .sorted(Ordering[SemVer].reverse)
      .map(_.render)
      .filter(_ != latestVersion)

    val versionsArchivedFile = websiteDir / "src" / "pages" / "versionsArchived.json"

    val versionsInJson = versions
      .map { v =>
        raw"""  {
             |    "name": "$v",
             |    "label": "$v"
             |  }""".stripMargin
      }
      .mkString("[\n", ",\n", "\n]")

    IO.write(versionsArchivedFile, versionsInJson)
  }

  def createMdocVariables(version: String): Map[String, String] = {
    val versionForDoc = version
    Map(
      "VERSION"                  -> versionForDoc,
      "SUPPORTED_SCALA_VERSIONS" -> {
        val versions = props
          .CrossScalaVersions
          .map(CrossVersion.binaryScalaVersion)
          .map(binVer => s"`$binVer`")
        if (versions.length > 1)
          s"${versions.init.mkString(", ")} and ${versions.last}"
        else
          versions.mkString
      },
    "SUPPORTED_SCALA_VERSIONS_FOR_SCALA_JS" -> {
      val versions = props
        .CrossScalaVersionsForScalaJsAndNative
        .map(CrossVersion.binaryScalaVersion)
        .map(binVer => s"`$binVer`")
      if (versions.length > 1)
        s"${versions.init.mkString(", ")} and ${versions.last}"
      else
        versions.mkString
    },
    )
  }

}

addCommandAlias(
  "docsCleanAll",
  "; docs/clean; docsV1/clean",
)
addCommandAlias(
  "docsMdocAll",
  "; docs/mdoc; docsV1/mdoc; docsCe3/mdoc",
)

lazy val props =
  new {

    private val GitHubRepo = findRepoOrgAndName

    val GitHubUsername = GitHubRepo.fold("kevin-lee")(_.orgToString)
    val RepoName       = "effectie-docs"

    val CodeRepoName = RepoName.stripSuffix("-docs")

    final val Scala2Versions = List(
      "2.13.16",
      "2.12.18",
    )
    final val Scala2Version  = Scala2Versions.head
//    final val Scala2Version  = Scala2Versions.last

    final val Scala3Version = "3.3.3"

//    final val ProjectScalaVersion = "2.12.13"
    val ProjectScalaVersion = Scala2Version
//    val ProjectScalaVersion = Scala3Version

    lazy val licenses = List("MIT" -> url("http://opensource.org/licenses/MIT"))

    val removeDottyIncompatible: ModuleID => Boolean =
      m =>
        m.name == "wartremover" ||
          m.name == "ammonite" ||
          m.name == "kind-projector" ||
          m.name == "better-monadic-for" ||
          m.name == "mdoc"

    val isScala3IncompatibleScalacOption: String => Boolean =
      _.startsWith("-P:wartremover")

    val CrossScalaVersions = (Scala3Version :: Scala2Versions).distinct

    val CrossScalaVersionsForScalaJsAndNative = CrossScalaVersions.filterNot(_.startsWith("2.12"))

    final val IncludeTest = "compile->compile;test->test"

    final val hedgehogLatestVersion = "0.13.0"

    val MunitVersion = "0.7.29"

    val MunitCatsEffectVersion = "1.0.7"

    val catsVersion = "2.12.0"

    val catsEffect2Version       = "2.4.1"
    val catsEffect2LatestVersion = "2.5.4"

    val catsEffect3Version          = "3.3.14"
    val catsEffect3ForNativeVersion = "3.7.0-RC1"

    final val cats2_0_0Version       = "2.0.0"
    final val catsEffect2_0_0Version = "2.0.0"

    final val monixVersion3_3_0 = "3.3.0"
    final val monixVersion      = "3.4.0"

    final val ExtrasVersion = "0.49.0"

    val ScalaJsMacrotaskExecutorVersion = "1.1.1"

    val ScalaJavaTimeVersion = "2.6.0"

  }

lazy val libs =
  new {
    val hedgehogVersion     = props.hedgehogLatestVersion
    lazy val hedgehogCore   = Def.setting("qa.hedgehog" %%% "hedgehog-core" % hedgehogVersion)
    lazy val hedgehogRunner = Def.setting("qa.hedgehog" %%% "hedgehog-runner" % hedgehogVersion)
    lazy val hedgehogSbt    = Def.setting("qa.hedgehog" %%% "hedgehog-sbt" % hedgehogVersion)

    lazy val hedgehogLibs =
      Def.setting(
        List(
          hedgehogCore.value,
          hedgehogRunner.value,
          hedgehogSbt.value,
        )
      )

    def libCatsCore(catsVersion: String)   = Def.setting("org.typelevel" %%% "cats-core" % catsVersion)
    def libCatsKernel(catsVersion: String) = Def.setting("org.typelevel" %%% "cats-kernel" % catsVersion)

    def libCatsEffect(catsEffectVersion: String) = Def.setting("org.typelevel" %%% "cats-effect" % catsEffectVersion)

    def libCatsEffectTestKit(catsEffect3Version: String) =
      Def.setting("org.typelevel" %%% "cats-effect-kernel-testkit" % catsEffect3Version)

    lazy val libCatsCore_2_0_0   = Def.setting("org.typelevel" %%% "cats-core" % props.cats2_0_0Version)
    lazy val libCatsEffect_2_0_0 = Def.setting("org.typelevel" %%% "cats-effect" % props.catsEffect2_0_0Version)

    lazy val libMonix3_3_0 = Def.setting("io.monix" %%% "monix" % props.monixVersion3_3_0)
    lazy val libMonix      = Def.setting("io.monix" %%% "monix" % props.monixVersion)

    lazy val extrasCore = Def.setting("io.kevinlee" %%% "extras-core" % props.ExtrasVersion)
    lazy val extrasCats = Def.setting("io.kevinlee" %%% "extras-cats" % props.ExtrasVersion)

    lazy val extrasConcurrent        = Def.setting("io.kevinlee" %%% "extras-concurrent" % props.ExtrasVersion)
    lazy val extrasConcurrentTesting = Def.setting("io.kevinlee" %%% "extras-concurrent-testing" % props.ExtrasVersion)

    lazy val scalaJavaTime = Def.setting("io.github.cquiroz" %%% "scala-java-time" % props.ScalaJavaTimeVersion)

    lazy val munit = Def.setting("org.scalameta" %%% "munit" % props.MunitVersion)

    lazy val tests = new {
      lazy val extrasHedgehogCatsEffect3 =
        Def.setting("io.kevinlee" %%% "extras-hedgehog-ce3" % props.ExtrasVersion % Test)
      lazy val extrasConcurrent        = Def.setting("io.kevinlee" %%% "extras-concurrent" % props.ExtrasVersion % Test)
      lazy val extrasConcurrentTesting =
        Def.setting("io.kevinlee" %%% "extras-concurrent-testing" % props.ExtrasVersion % Test)

      lazy val scalaJsMacrotaskExecutor =
        Def.setting("org.scala-js" %%% "scala-js-macrotask-executor" % props.ScalaJsMacrotaskExecutorVersion % Test)

      lazy val munit = Def.setting("org.scalameta" %%% "munit" % props.MunitVersion % Test)

      lazy val munitCatsEffect3 =
        Def.setting("org.typelevel" %%% "munit-cats-effect-3" % props.MunitCatsEffectVersion % Test)
    }
  }

def isScala3(scalaVersion: String): Boolean = scalaVersion.startsWith("3")

def libraryDependenciesPostProcess(
  isDotty: Boolean,
  libraries: Seq[ModuleID],
): Seq[ModuleID] =
  if (isDotty)
    libraries.filterNot(props.removeDottyIncompatible)
  else
    libraries
