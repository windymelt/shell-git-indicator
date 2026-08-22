package dev.capslock.shellgitindicator

import io.AnsiColor._

enum RepositoryStatus:
  override def toString(): String = this match {
    case Clean => s"${GREEN}clean${RESET}"
    case Dirty => s"${YELLOW}dirty${RESET}"
  }
  case Clean, Dirty

enum LocalRemoteStatus:
  override def toString(): String = this match {
    case Synced   => s"${GREEN}synced${RESET}"
    case Ahead    => s"${YELLOW}need-pull${RESET}"
    case Behind   => s"${YELLOW}need-push${RESET}"
    case Diverged => s"${RED}remote-is-diverged${RESET}"
  }
  case Synced, Ahead, Behind, Diverged

def formatBranch(br: String): String = br match
  case "main"   => s"${YELLOW}$br${RESET}"
  case "master" => s"${YELLOW}$br${RESET}"
  case _        => br

def gitText(args: String*): Option[String] =
  try
    val result = os
      .proc(Seq("git") ++ args)
      .call(check = false, stderr = os.Pipe)
    if result.exitCode == 0 then Some(result.out.text().trim) else None
  catch case _: Throwable => None

@main def main(args: String*): Unit =
  if !checkCwdIsGit() then return // do nothing
  val basename = gitText("rev-parse", "--show-toplevel").map(r => os.Path(r).last)

  val statusEnum = gitText("status", "--porcelain").map { s =>
    if s.isEmpty then RepositoryStatus.Clean else RepositoryStatus.Dirty
  }

  val branch = gitText("rev-parse", "--abbrev-ref", "HEAD")
  val branchName = branch.getOrElse("HEAD")
  val branchDisplay = branch.map(formatBranch).getOrElse("N/A")

  val localRemoteStatus = gitText(
    "rev-list",
    "--left-right",
    "--count",
    s"$branchName...origin/$branchName", // assumes remote is origin
  ).flatMap { s =>
    val parts = s.split("\t")
    for
      left  <- parts.lift(0).flatMap(_.toIntOption)
      right <- parts.lift(1).flatMap(_.toIntOption)
    yield (left, right) match {
      case (0, 0) => LocalRemoteStatus.Synced
      case (0, _) => LocalRemoteStatus.Ahead
      case (_, 0) => LocalRemoteStatus.Behind
      case _      => LocalRemoteStatus.Diverged
    }
  }

  val sb = StringBuilder(s"(${basename.getOrElse("N/A")}:$branchDisplay")
  statusEnum match
    case Some(RepositoryStatus.Clean) => ()
    case Some(RepositoryStatus.Dirty) => sb.append(s" ${RepositoryStatus.Dirty}")
    case None                         => sb.append(" N/A")
  localRemoteStatus match
    case Some(LocalRemoteStatus.Synced) => ()
    case Some(s)                        => sb.append(s" $s")
    case None                           => sb.append(" N/A")
  sb.append(")")

  print(sb.result())

def checkCwdIsGit(): Boolean =
  try
    os.proc("git", "rev-parse", "--is-inside-work-tree")
      .call(check = false, stderr = os.Pipe)
      .exitCode == 0
  catch case _: Throwable => false
