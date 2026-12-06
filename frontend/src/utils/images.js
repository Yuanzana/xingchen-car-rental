// 站点与车辆图片全部放在本地（public/img）。
// 之前每辆车都实时请求外部文生图接口按车名生成，该接口现已要求登录、不再生成新图，
// 列表里大部分车辆只能显示"图片生成中"的占位图，换一个没有缓存的浏览器甚至全部空白。

// 车商没有设置封面图时，按车型分类使用默认图
const CATEGORY_IMAGE = {
  1: '/img/cars/cat-1.webp', // 经济型
  2: '/img/cars/cat-2.webp', // 舒适型
  3: '/img/cars/cat-3.webp', // 豪华型
  4: '/img/cars/cat-4.webp', // SUV
  5: '/img/cars/cat-5.webp', // MPV
  6: '/img/cars/cat-6.webp' // 新能源
}

/** 车辆图片：优先车商设置的封面图（coverImg），否则按车型分类取本地图 */
export function carImage(car) {
  if (car?.coverImg) return car.coverImg
  return CATEGORY_IMAGE[car?.category] || CATEGORY_IMAGE[2]
}

export const HERO_IMAGE = '/img/site/hero.webp'
export const LOGIN_IMAGE = '/img/site/login.webp'
export const CTA_IMAGE = '/img/site/cta.webp'
