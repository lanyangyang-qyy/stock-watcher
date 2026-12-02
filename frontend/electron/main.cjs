const { app, BrowserWindow } = require('electron')
const path = require('path')

// 开发模式：加载 vite dev server（5173）；打包后：加载 dist 构建产物
const isDev = !app.isPackaged

function createWindow() {
  const win = new BrowserWindow({
    width: 430,
    height: 800,
    autoHideMenuBar: true,
    title: 'stock-watcher 智能盯盘',
    webPreferences: {
      preload: path.join(__dirname, 'preload.cjs')
    }
  })

  if (isDev) {
    win.loadURL('http://localhost:5173')
  } else {
    win.loadFile(path.join(__dirname, '../dist/index.html'))
  }
}

app.whenReady().then(() => {
  createWindow()
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow()
  })
})

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit()
})
