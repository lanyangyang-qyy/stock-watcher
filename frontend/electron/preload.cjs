const { contextBridge } = require('electron')

// Electron 壳内固定连本机后端；以后后端部署到云服务器，改成服务器地址即可
contextBridge.exposeInMainWorld('ELECTRON_API_BASE', 'http://localhost:8806')
