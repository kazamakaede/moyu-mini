import { Menu, Tray, app, nativeImage } from 'electron'

const TRAY_ICON = `data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAAAXNSR0IArs4c6QAAAARnQU1BAACxjwv8YQUAAAAJcEhZcwAADsMAAA7DAcdvqGQAAAJzSURBVFhH7Vc9SBxBFL7SMmXKlClT2iV1vEPBxkpSxsorUoQ02ojg3fkDEoQUooWCICIEE4ggKGh1kIigICIoKApieYjwXt5385a7mX3u7ca9Lh98xe1+876ZN+/NzhX+41/xforf9FX4XUT81lfdwdsx7ilV+UNpmlZLNWqUasw2aaNYoY/9M/xChz4fCCiBr21Dm8Uq3cuYMiauYbIDq5BAB5ZBetKxxHmlIdMDg8T83A6ajcgG6kRDd4auPBfziJhEscqv1eJpYM+en3abWFTH4kThWIPzokxiRq3iaLZaxmrPTmrImfFSLX24drMGxTm6zPxlrcVPK7bOJk2qpQ9Jzw97APPgHPPsT+aTK07E5R3z11/MQ/N2HEc6VssWUBxIjzVgYpP54VEd2gCzwwvmsxt90AboMRErHhjrCDHvtYRLexoxwGbd133b0RcBtv74uogygQG1dsCDUDSyqFECYOWhFqyfqyAA4sT1VFZrB6sAkUILW799XcSVfRUEQBYN/bhaO/RVaCgUobotYN9DLbh9pIIAiBNqJeOf1doBZ3UoAp9K69i6r0MbWoV6duvrImLBau2Aw8ESov1QSBawFUg7CtIyPzhNakfqVesWkr4BWPHuiUbuAGRt6rsdx5Gu1dKHvByPi31iRdhTtB1WHxGFhufDC/a4dhZrtKiWPtw2JF238mHi/RFfK2tQfqQNtbKhWejSF5EaqS4lIpRjOf+tiLVeEtzBlOsk/JMvDXA4SU3I9doMmJLUyLTyEM2aaP4ZsYJ3ovxJSbPnaYDWQf9K0MQCbWZMJpzpGp4VMgkUKS6vOLiUVO6qaXdQKPwFZLqk2ULTzLQAAAAASUVORK5CYII=`

let tray: Tray | null = null

/** 托盘图标默认落在 Windows 的「隐藏的图标」区域，避免任务栏按钮反复出现/消失 */
export function createTray(onShow: () => void): void {
  if (tray) return
  const image = nativeImage.createFromDataURL(TRAY_ICON)
  if (image.isEmpty()) return
  tray = new Tray(image)
  tray.setToolTip('Workspace')
  tray.setContextMenu(
    Menu.buildFromTemplate([
      { label: '显示窗口', click: () => onShow() },
      { type: 'separator' },
      { label: '退出', click: () => app.quit() }
    ])
  )
  tray.on('double-click', () => onShow())
}

export function destroyTray(): void {
  tray?.destroy()
  tray = null
}

export function isTrayCreated(): boolean {
  return tray !== null
}
