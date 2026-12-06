<template>
  <div class="filters">
    <div class="filter-group">
      <div class="filter-label">车型</div>
      <div class="chips">
        <button :class="['chip', { active: !query.category }]" @click="setCategory(null)">不限</button>
        <button v-for="c in categories" :key="c.value"
                :class="['chip', { active: query.category === c.value }]"
                @click="setCategory(c.value)">{{ c.label }}</button>
      </div>
    </div>

    <div class="filter-group">
      <div class="filter-label">座位</div>
      <div class="chips">
        <button :class="['chip', { active: !query.seats }]" @click="query.seats = 0">不限</button>
        <button :class="['chip', { active: query.seats === 5 }]" @click="query.seats = 5">5 座</button>
        <button :class="['chip', { active: query.seats === 7 }]" @click="query.seats = 7">7 座</button>
      </div>
    </div>

    <div class="filter-group">
      <div class="filter-label">日租金</div>
      <div class="chips">
        <button :class="['chip', { active: !query.maxPrice && !query.minPrice }]" @click="setPrice(null, null)">不限</button>
        <button v-for="p in prices" :key="p.label"
                :class="['chip', { active: query.minPrice === p.min && query.maxPrice === p.max }]"
                @click="setPrice(p.min, p.max)">{{ p.label }}</button>
      </div>
    </div>

    <div class="filter-group">
      <div class="filter-label">品牌</div>
      <el-select v-model="query.brandId" clearable placeholder="全部品牌" style="width: 100%">
        <el-option v-for="b in brands" :key="b.id" :label="b.name" :value="b.id" />
      </el-select>
    </div>

    <div class="filter-group">
      <div class="filter-label">排序</div>
      <el-select v-model="query.sort" style="width: 100%">
        <el-option label="推荐排序" value="" />
        <el-option label="价格从低到高" value="price,asc" />
        <el-option label="价格从高到低" value="price,desc" />
        <el-option label="评分优先" value="score,desc" />
      </el-select>
    </div>

    <div class="filter-actions">
      <el-button style="flex: 1" @click="reset">重置</el-button>
      <el-button type="primary" style="flex: 1" @click="emit('apply')">应用筛选</el-button>
    </div>
  </div>
</template>

<script setup>
const props = defineProps({
  query: { type: Object, required: true },
  brands: { type: Array, default: () => [] }
})
const emit = defineEmits(['apply', 'reset'])

const categories = [
  { label: '经济', value: 1 },
  { label: '舒适', value: 2 },
  { label: '豪华', value: 3 },
  { label: 'SUV', value: 4 },
  { label: 'MPV', value: 5 },
  { label: '新能源', value: 6 }
]
const prices = [
  { label: '¥300 内', min: null, max: 300 },
  { label: '¥500 内', min: null, max: 500 },
  { label: '¥800 内', min: null, max: 800 },
  { label: '¥800 以上', min: 800, max: null }
]

function setCategory(value) {
  props.query.category = value
}

function setPrice(min, max) {
  props.query.minPrice = min
  props.query.maxPrice = max
}

function reset() {
  props.query.category = null
  props.query.brandId = null
  props.query.seats = 0
  props.query.minPrice = null
  props.query.maxPrice = null
  props.query.sort = ''
  emit('reset')
}
</script>

<style scoped>
.filters {
  display: flex;
  flex-direction: column;
  gap: 22px;
}
.filter-label {
  margin-bottom: 10px;
  color: var(--ink);
  font-size: 13px;
  font-weight: 600;
}
.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}
.chip {
  height: 30px;
  padding: 0 11px;
  border: 1px solid var(--line);
  border-radius: 4px;
  background: #fff;
  color: var(--muted);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.18s;
}
.chip:hover {
  border-color: var(--brand);
  color: var(--ink);
}
.chip.active {
  border-color: var(--brand-strong);
  background: var(--brand-soft);
  color: var(--brand-deep);
  font-weight: 600;
}
.filter-actions {
  display: flex;
  gap: 8px;
  padding-top: 4px;
}
</style>
