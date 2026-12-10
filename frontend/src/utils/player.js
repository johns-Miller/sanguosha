const KEY = 'sgs_player_id'
const NAME_KEY = 'sgs_player_name'

export function getPlayerId() {
  let id = sessionStorage.getItem(KEY)
  if (!id) {
    id = 'p_' + Math.random().toString(36).slice(2, 10) + Date.now().toString(36).slice(-4)
    sessionStorage.setItem(KEY, id)
  }
  return id
}

export function getSavedName() {
  return localStorage.getItem(NAME_KEY) || ''
}

export function saveName(name) {
  localStorage.setItem(NAME_KEY, name || '')
}