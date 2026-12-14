;(function () {
  var theme = new URLSearchParams(location.search).get('theme')
  document.documentElement.setAttribute('data-theme', theme === 'light' ? 'light' : 'dark')
})()
