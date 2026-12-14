import { createRouter, createWebHistory } from 'vue-router'
import Lobby from '../views/Lobby.vue'
import Game from '../views/Game.vue'
import Login from '../views/Login.vue'

const routes = [
  { path: '/', name: 'lobby', component: Lobby },
  { path: '/login', name: 'login', component: Login },
  { path: '/room/:roomId', name: 'game', component: Game, props: true },
  { path: '/watch/:roomId', name: 'watch', component: Game, props: true }
]

export default createRouter({
  history: createWebHistory(),
  routes
})