<script setup lang="ts">
import { ref, computed } from 'vue'
import { 
  LayoutDashboard, Calendar, Ticket, LogOut, Search, Bell, 
  Wallet, CheckCircle2, ChevronRight, TrendingUp, TrendingDown, 
  PlusCircle, Layers, ScanLine
} from 'lucide-vue-next'

// --- REAL BACKEND LOGIC RESTORED ---
definePageMeta({ middleware: "auth" });
const { data, refresh } = await useFetch("/api/me");
const user = computed(() => data.value?.user);

const workspaceLink = computed(() => {
  if (user.value?.role === "SUPER_ADMIN") return "/admin";
  if (user.value?.role === "EVENT_ORGANIZER") return "/organizer";
  return "/events";
});

const displayRole = computed(() => {
  if (user.value?.role === "EVENT_ORGANIZER") return "Organizer";
  if (user.value?.role === "SUPER_ADMIN") return "Admin";
  return "Attendee";
});

// --- PLACEHOLDER DATA (Safe to keep so the UI looks full) ---
const mockStats = [
  { label: "Tickets Sold", value: "142", trend: "+12%", sub: "vs last week", icon: Ticket, trendColor: "emerald" },
  { label: "Revenue", value: "₱28,400", trend: "+8%", sub: "from 3 events", icon: Wallet, trendColor: "emerald" },
  { label: "Check-ins", value: "87", trend: "-3%", sub: "current event", icon: CheckCircle2, trendColor: "rose" },
];

const upcomingEvents = [
  { name: "Tech Symposium 2026", date: "Oct 24", sold: 142, capacity: 200, status: "Live" },
  { name: "Acoustic Night", date: "Nov 02", sold: 85, capacity: 150, status: "Upcoming" },
];

const checkIns = [
  { name: "JD", tier: "VIP", time: "2m ago" },
  { name: "AS", tier: "General", time: "5m ago" },
  { name: "MK", tier: "VIP", time: "12m ago" },
];

const activeTab = ref('7D')

async function logout() {
  await $fetch("/api/auth/logout", { method: "POST" });
  await navigateTo("/login");
}
</script>

<template>
  <!-- Root Layout with Light/Bluish Background -->
  <div class="relative flex min-h-screen bg-slate-50 font-sans text-slate-800 overflow-hidden selection:bg-indigo-100 selection:text-indigo-900">
    
    <!-- Soft Aurora Glows -->
    <div class="pointer-events-none absolute -left-20 -top-40 h-[600px] w-[600px] rounded-full bg-cyan-200/40 blur-[120px]"></div>
    <div class="pointer-events-none absolute right-0 top-0 h-[500px] w-[500px] rounded-full bg-indigo-200/40 blur-[100px]"></div>
    
    <!-- Dot Grid Texture -->
    <div class="pointer-events-none absolute inset-0 opacity-[0.04]" style="background-image: radial-gradient(rgba(0,0,0,1) 1px, transparent 1px); background-size: 24px 24px;"></div>

    <!-- ==================== SIDEBAR ==================== -->
    <aside class="relative z-20 hidden w-64 shrink-0 flex-col justify-between border-r border-slate-200/60 bg-white/60 p-4 backdrop-blur-md lg:flex">
      <div>
        <!-- Brand -->
        <div class="flex items-center gap-3 px-2 py-4">
          <div class="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-600 text-lg font-bold text-white shadow-md shadow-indigo-600/20">
            C
          </div>
          <span class="text-sm font-semibold tracking-wide text-slate-900">Campus Events</span>
        </div>

        <!-- Nav -->
        <nav class="mt-6 space-y-1">
          <a href="/dashboard" class="flex items-center gap-3 rounded-lg bg-indigo-50/50 px-3 py-2 text-sm font-medium text-indigo-700 border border-indigo-100 transition">
            <LayoutDashboard class="h-4 w-4 text-indigo-600" />
            Dashboard
          </a>
          <a href="/events" class="flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium text-slate-500 transition hover:bg-slate-100 hover:text-slate-900">
            <Calendar class="h-4 w-4" />
            My Events
          </a>
          <a href="/tickets" class="flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium text-slate-500 transition hover:bg-slate-100 hover:text-slate-900">
            <Ticket class="h-4 w-4" />
            Tickets
          </a>
        </nav>
      </div>

      <!-- Profile Footer -->
      <div class="flex items-center justify-between rounded-xl border border-slate-200/60 bg-white/50 p-3 shadow-sm">
        <div class="flex items-center gap-3 overflow-hidden">
          <div class="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-indigo-500 to-cyan-500 text-sm font-bold text-white uppercase">
            {{ user?.username?.charAt(0) || 'U' }}
          </div>
          <div class="min-w-0 flex-1">
            <p class="truncate text-sm font-medium text-slate-900 capitalize">{{ user?.username }}</p>
            <p class="truncate text-xs font-medium text-indigo-600">{{ displayRole }}</p>
          </div>
        </div>
        <button @click="logout" class="rounded-lg border border-transparent bg-transparent p-2 text-slate-400 transition hover:bg-slate-100 hover:text-rose-500">
          <LogOut class="h-4 w-4" />
        </button>
      </div>
    </aside>

    <!-- ==================== MAIN CONTENT ==================== -->
    <main class="relative z-10 flex h-screen flex-1 flex-col overflow-y-auto">
      
      <!-- Sticky Header -->
      <header class="sticky top-0 z-30 flex h-16 shrink-0 items-center justify-between border-b border-slate-200/60 bg-slate-50/80 px-8 backdrop-blur-md">
        <!-- Breadcrumb -->
        <div class="flex items-center gap-2 text-sm text-slate-500">
          <span class="hover:text-slate-900 cursor-pointer transition">Campus Events</span>
          <span class="text-slate-400">/</span>
          <span class="font-medium text-slate-900">Overview</span>
        </div>

        <!-- Right Actions -->
        <div class="flex items-center gap-4">
          <!-- Quick Search -->
          <button class="flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-1.5 text-xs text-slate-500 shadow-sm transition hover:bg-slate-50 hover:text-slate-900">
            <Search class="h-3.5 w-3.5" />
            <span>Search...</span>
            <kbd class="ml-2 rounded bg-slate-100 px-1.5 py-0.5 text-[10px] font-medium text-slate-400">⌘K</kbd>
          </button>
          
          <!-- Notifications -->
          <button class="relative rounded-full border border-slate-200 bg-white p-2 text-slate-500 shadow-sm transition hover:bg-slate-50 hover:text-slate-900">
            <Bell class="h-4 w-4" />
            <span class="absolute right-2 top-2 flex h-2 w-2">
              <span class="absolute inline-flex h-full w-full animate-ping rounded-full bg-indigo-400 opacity-75"></span>
              <span class="relative inline-flex h-2 w-2 rounded-full bg-indigo-500"></span>
            </span>
          </button>
        </div>
      </header>

      <!-- Inner Dashboard Body -->
      <div class="mx-auto w-full max-w-7xl space-y-8 px-8 py-8">
        
        <!-- Page Header -->
        <div class="flex flex-col items-start justify-between gap-4 sm:flex-row sm:items-center">
          <div>
            <h1 class="text-2xl font-semibold tracking-tight text-slate-900 capitalize">
              Hello, {{ user?.username }} 👋
            </h1>
            <p class="mt-1 text-sm text-slate-500">Here is what's happening with your events today.</p>
          </div>
          <!-- Primary CTA -->
          <NuxtLink :to="workspaceLink" class="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-5 py-2.5 text-sm font-medium text-white shadow-sm transition hover:bg-indigo-700 active:scale-[0.98]">
            Open Workspace
            <ChevronRight class="h-4 w-4" />
          </NuxtLink>
        </div>

        <!-- KPI Grid -->
        <div class="grid grid-cols-1 gap-6 sm:grid-cols-3">
          <div v-for="stat in mockStats" :key="stat.label" 
               class="group relative overflow-hidden rounded-2xl border border-slate-200/80 bg-white/80 p-6 shadow-sm backdrop-blur-xl transition-all duration-200 hover:border-slate-300 hover:shadow-md">
            <div class="flex items-center justify-between">
              <p class="text-sm font-medium text-slate-500">{{ stat.label }}</p>
              <component :is="stat.icon" class="h-4 w-4 text-slate-400 group-hover:text-indigo-500 transition-colors" />
            </div>
            <div class="mt-4 flex items-baseline gap-3">
              <p class="text-3xl font-semibold tracking-tight text-slate-900 tabular-nums">{{ stat.value }}</p>
              
              <!-- Dynamic Trend Badge -->
              <div class="flex items-center gap-1 rounded-full border px-2 py-0.5 text-xs font-medium shadow-sm"
                   :class="stat.trendColor === 'rose' 
                     ? 'bg-rose-50 text-rose-600 border-rose-200' 
                     : 'bg-emerald-50 text-emerald-600 border-emerald-200'">
                <component :is="stat.trendColor === 'rose' ? TrendingDown : TrendingUp" class="h-3 w-3" />
                {{ stat.trend }}
              </div>
            </div>
            <p class="mt-1 text-xs text-slate-400">{{ stat.sub }}</p>
            
            <!-- Micro Sparkline -->
            <svg class="absolute bottom-0 left-0 h-12 w-full stroke-indigo-500/10 fill-indigo-500/5 transition-all group-hover:stroke-indigo-500/20 group-hover:fill-indigo-500/10" viewBox="0 0 100 20" preserveAspectRatio="none">
              <path d="M0 20 L0 15 C 10 18, 20 10, 30 12 C 40 14, 50 5, 60 8 C 70 11, 80 2, 90 5 L 100 2 L 100 20 Z" vector-effect="non-scaling-stroke" />
            </svg>
          </div>
        </div>

        <!-- Bento Grid -->
        <div class="grid grid-cols-1 gap-6 lg:grid-cols-12">
          
          <!-- Left Column -->
          <div class="space-y-6 lg:col-span-8">
            
            <!-- Spline Chart Card -->
            <div class="rounded-2xl border border-slate-200/80 bg-white/80 p-6 shadow-sm backdrop-blur-xl">
              <div class="flex items-center justify-between">
                <h3 class="text-base font-semibold text-slate-900">Ticket Sales Velocity</h3>
                
                <!-- Tabs -->
                <div class="flex space-x-1 rounded-full border border-slate-200 bg-slate-100/50 p-1 shadow-inner">
                  <button @click="activeTab = '7D'" 
                          :class="['rounded-full px-4 py-1 text-xs font-medium transition', 
                                   activeTab === '7D' ? 'bg-white text-indigo-600 shadow-sm border border-slate-200/50' : 'text-slate-500 hover:text-slate-900']">
                    7D
                  </button>
                  <button @click="activeTab = '30D'" 
                          :class="['rounded-full px-4 py-1 text-xs font-medium transition', 
                                   activeTab === '30D' ? 'bg-white text-indigo-600 shadow-sm border border-slate-200/50' : 'text-slate-500 hover:text-slate-900']">
                    30D
                  </button>
                </div>
              </div>
              
              <!-- SVG Spline Chart -->
              <div class="relative mt-8 h-56 w-full">
                <svg class="h-full w-full" viewBox="0 0 800 200" preserveAspectRatio="none">
                  <defs>
                    <linearGradient id="chartGradientLight" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stop-color="#6366f1" stop-opacity="0.2"/>
                      <stop offset="100%" stop-color="#6366f1" stop-opacity="0"/>
                    </linearGradient>
                    <filter id="glowLight" x="-20%" y="-20%" width="140%" height="140%">
                      <feGaussianBlur stdDeviation="3" result="blur" />
                      <feComposite in="SourceGraphic" in2="blur" operator="over" />
                    </filter>
                  </defs>

                  <!-- Gridlines -->
                  <line x1="0" y1="40" x2="800" y2="40" stroke="rgba(0,0,0,0.04)" stroke-width="1" />
                  <line x1="0" y1="80" x2="800" y2="80" stroke="rgba(0,0,0,0.04)" stroke-width="1" />
                  <line x1="0" y1="120" x2="800" y2="120" stroke="rgba(0,0,0,0.04)" stroke-width="1" />
                  <line x1="0" y1="160" x2="800" y2="160" stroke="rgba(0,0,0,0.04)" stroke-width="1" />

                  <!-- Area Fill -->
                  <path d="M 0 160 C 100 120, 150 50, 250 90 S 400 20, 500 60 S 700 10, 800 40 L 800 200 L 0 200 Z" fill="url(#chartGradientLight)" />
                  
                  <!-- Glowing Line -->
                  <path d="M 0 160 C 100 120, 150 50, 250 90 S 400 20, 500 60 S 700 10, 800 40" fill="none" stroke="#4f46e5" stroke-width="2.5" filter="url(#glowLight)" vector-effect="non-scaling-stroke" />
                  
                  <!-- Data Points -->
                  <circle cx="250" cy="90" r="3" fill="#ffffff" stroke="#4f46e5" stroke-width="2" />
                  <circle cx="500" cy="60" r="3" fill="#ffffff" stroke="#4f46e5" stroke-width="2" />
                  <circle cx="800" cy="40" r="3" fill="#ffffff" stroke="#4f46e5" stroke-width="2" />
                </svg>
                <!-- X-Axis Labels -->
                <div class="absolute bottom-0 w-full flex justify-between text-[10px] text-slate-400 pt-2 font-medium">
                  <span>Mon</span><span>Tue</span><span>Wed</span><span>Thu</span><span>Fri</span><span>Sat</span><span>Sun</span>
                </div>
              </div>
            </div>

            <!-- Upcoming Events -->
            <div class="rounded-2xl border border-slate-200/80 bg-white/80 p-6 shadow-sm backdrop-blur-xl">
              <h3 class="mb-4 text-base font-semibold text-slate-900">Upcoming Events</h3>
              <div class="space-y-4">
                <div v-for="event in upcomingEvents" :key="event.name" class="flex items-center justify-between rounded-xl border border-slate-100 bg-slate-50/50 p-4 transition hover:bg-slate-50 hover:border-slate-200">
                  <div class="flex flex-col gap-1">
                    <p class="text-sm font-medium text-slate-900">{{ event.name }}</p>
                    <div class="flex items-center gap-3 text-xs text-slate-500">
                      <span>{{ event.date }}</span>
                      <div class="h-1 w-1 rounded-full bg-slate-300"></div>
                      <span class="rounded-full px-2 py-0.5 text-[10px] font-medium border" :class="event.status === 'Live' ? 'bg-emerald-50 text-emerald-600 border-emerald-200' : 'bg-indigo-50 text-indigo-600 border-indigo-200'">{{ event.status }}</span>
                    </div>
                  </div>
                  <div class="text-right">
                    <p class="text-xs text-slate-500 tabular-nums"><span class="text-slate-900 font-medium">{{ event.sold }}</span> / {{ event.capacity }} sold</p>
                    <div class="mt-1 h-1.5 w-24 overflow-hidden rounded-full bg-slate-200">
                      <div class="h-full bg-indigo-500 rounded-full" :style="{ width: `${(event.sold / event.capacity) * 100}%` }"></div>
                    </div>
                  </div>
                </div>
              </div>
            </div>

          </div>

          <!-- Right Column -->
          <div class="space-y-6 lg:col-span-4">
            
            <!-- Quick Actions -->
            <div class="rounded-2xl border border-slate-200/80 bg-white/80 p-6 shadow-sm backdrop-blur-xl">
              <h3 class="mb-4 text-base font-semibold text-slate-900">Quick Actions</h3>
              <div class="space-y-2">
                <a href="#" class="group flex items-center justify-between rounded-xl border border-transparent p-3 transition hover:border-slate-200 hover:bg-slate-50">
                  <div class="flex items-center gap-3">
                    <div class="flex h-8 w-8 items-center justify-center rounded-lg bg-cyan-50 text-cyan-600 border border-cyan-100"><PlusCircle class="h-4 w-4" /></div>
                    <div>
                      <p class="text-sm font-medium text-slate-900">Create Event</p>
                      <p class="text-[11px] text-slate-500">Publish a new event</p>
                    </div>
                  </div>
                  <ChevronRight class="h-4 w-4 text-slate-300 transition group-hover:translate-x-1 group-hover:text-indigo-500" />
                </a>
                <a href="#" class="group flex items-center justify-between rounded-xl border border-transparent p-3 transition hover:border-slate-200 hover:bg-slate-50">
                  <div class="flex items-center gap-3">
                    <div class="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600 border border-indigo-100"><Layers class="h-4 w-4" /></div>
                    <div>
                      <p class="text-sm font-medium text-slate-900">Manage Tiers</p>
                      <p class="text-[11px] text-slate-500">Edit ticket pricing</p>
                    </div>
                  </div>
                  <ChevronRight class="h-4 w-4 text-slate-300 transition group-hover:translate-x-1 group-hover:text-indigo-500" />
                </a>
                <a href="#" class="group flex items-center justify-between rounded-xl border border-transparent p-3 transition hover:border-slate-200 hover:bg-slate-50">
                  <div class="flex items-center gap-3">
                    <div class="flex h-8 w-8 items-center justify-center rounded-lg bg-purple-50 text-purple-600 border border-purple-100"><ScanLine class="h-4 w-4" /></div>
                    <div>
                      <p class="text-sm font-medium text-slate-900">Scan QR</p>
                      <p class="text-[11px] text-slate-500">Verify attendees</p>
                    </div>
                  </div>
                  <ChevronRight class="h-4 w-4 text-slate-300 transition group-hover:translate-x-1 group-hover:text-indigo-500" />
                </a>
              </div>
            </div>

            <!-- Recent Check-ins -->
            <div class="rounded-2xl border border-slate-200/80 bg-white/80 p-6 shadow-sm backdrop-blur-xl">
              <div class="mb-4 flex items-center justify-between">
                <h3 class="text-base font-semibold text-slate-900">Recent Check-ins</h3>
                <span class="flex h-2 w-2 rounded-full bg-emerald-500 shadow-[0_0_8px_rgba(16,185,129,0.5)]"></span>
              </div>
              <div class="space-y-4">
                <div v-for="person in checkIns" :key="person.name" class="flex items-center justify-between">
                  <div class="flex items-center gap-3">
                    <div class="flex h-8 w-8 items-center justify-center rounded-full bg-slate-100 text-xs font-bold text-slate-600 border border-slate-200">{{ person.name }}</div>
                    <div>
                      <p class="text-sm font-medium text-slate-900">Attendee {{ person.name }}</p>
                      <span class="inline-flex items-center rounded px-1.5 py-0.5 text-[10px] font-medium border" :class="person.tier === 'VIP' ? 'bg-purple-50 text-purple-600 border-purple-200' : 'bg-slate-100 text-slate-600 border-slate-200'">{{ person.tier }}</span>
                    </div>
                  </div>
                  <span class="text-[11px] text-slate-400 tabular-nums">{{ person.time }}</span>
                </div>
              </div>
            </div>

          </div>
        </div>

      </div>
    </main>
  </div>
</template>