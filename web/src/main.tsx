import '@fontsource-variable/inter/wght.css'
import { render } from 'preact'
import { lockScreen } from './media'
import { followHistory } from './nav'
import { player, run, watchSize } from './state'
import './style.css'
import { App, shortcuts } from './ui/app'
import { watchVersions } from './update'

watchSize()
run()
lockScreen(player)
followHistory()
shortcuts()
watchVersions()
render(<App />, document.getElementById('app')!)
