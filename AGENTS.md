# AI 協作規則（給所有 AI 助理：Claude Code、Codex、Copilot、Cursor 等）

本專案為多人共編的 Android 專案。任何 AI 助理在修改程式碼前，**必須**遵守以下 Git 流程。

## 1. 絕對不要直接在 `master` 上工作

- 開始修改前，先執行 `git branch --show-current` 確認目前分支。
- 如果目前在 `master`，**先建立新分支再動任何檔案**：
  ```bash
  git checkout master
  git pull origin master
  git checkout -b <type>/<簡短描述>
  ```
- **禁止** `git push origin master`、**禁止** 對 `master` 做 `git push --force`。
- **禁止** 自行 merge PR，合併一律由組員在 GitHub 上審核後進行。

## 2. 分支命名

格式：`<type>/<簡短英文描述>`，全小寫、用 `-` 連接。

| type       | 用途               | 範例                       |
|------------|--------------------|----------------------------|
| `feature`  | 新功能             | `feature/login-page`       |
| `fix`      | 修 bug             | `fix/crash-on-rotate`      |
| `refactor` | 重構（不改行為）   | `refactor/firestore-repo`  |
| `docs`     | 文件               | `docs/update-readme`       |
| `chore`    | 設定、依賴、雜項   | `chore/bump-gradle`        |

## 3. Commit

- 一個 commit 做一件事，訊息格式：`<type>: <說明>`，例如 `feat: 新增登入頁面`。
- 不要 commit 這些檔案：`local.properties`、`.idea/`、`build/`、任何含密碼或私密金鑰的檔案。
- 不要修改、刪除 `app/google-services.json`，也不要把它加進 `.gitignore`。這個檔案是組員共用的 Firebase 設定，需要更新時由組員從 Firebase 後台重新下載。

## 4. 開 PR

```bash
git push -u origin <分支名稱>
gh pr create --base master --title "<type>: <說明>" --body "<內容>"
```

PR 描述需包含：
- **做了什麼**：變更摘要
- **為什麼**：動機或對應的問題
- **如何測試**：在模擬器/手機上怎麼驗證

## 5. 開 PR 前的檢查

- 先同步最新的 `master`，有衝突就在自己的分支上解決：
  ```bash
  git fetch origin
  git rebase origin/master   # 或 git merge origin/master
  ```
- 確認可以編譯：`./gradlew assembleDebug`（Windows：`gradlew.bat assembleDebug`）
- 不要修改與本次任務無關的檔案。若有修改 `firestore.rules`，需在 PR 中特別註明。

## 6. PR 合併後刪除分支

PR 被組員 merge 之後，清掉已經用完的分支：

```bash
git checkout master
git pull origin master
git branch -d <分支名稱>                  # 刪除本地分支
git push origin --delete <分支名稱>       # 刪除遠端分支（若 GitHub 沒有自動刪除）
git fetch --prune                         # 清掉本地已不存在的遠端分支紀錄
```

- 只能刪除**自己建立且已經 merge** 的分支。
- 使用 `git branch -d`（小寫），**不要**用 `-D` 強制刪除；如果 `-d` 失敗，代表分支還沒合併，應停下來詢問使用者。
- **禁止**刪除 `master` 或其他組員的分支。
