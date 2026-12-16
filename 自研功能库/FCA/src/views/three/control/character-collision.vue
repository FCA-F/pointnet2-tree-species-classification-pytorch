<template>
    <div ref="container" class="page-container"></div>
</template>
<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import * as THREE from 'three'
import { FBXLoader } from 'three/examples/jsm/Addons.js'
import { initThree } from '@/utils/three'
import RAPIER from '@dimforge/rapier3d'

let scene: THREE.Scene
let camera: THREE.PerspectiveCamera
let renderer: THREE.WebGLRenderer
let controls: ReturnType<typeof initThree>['orbitControls']
let world: RAPIER.World
let playerBody: RAPIER.RigidBody | undefined
let playerCollider: RAPIER.Collider | undefined
let characterController: RAPIER.KinematicCharacterController | undefined
let group: { mesh: THREE.Mesh, body: RAPIER.RigidBody }[] = []

const MODEL_URL = '/three/model/fbx/People.fbx'
const WALK_ANIMATION_URL = '/three/model/fbx/Walking.fbx'
const IDLE_ANIMATION_URL = '/three/model/fbx/Idle.fbx'
const RUN_ANIMATION_URL = '/three/model/fbx/Running.fbx'
const JUMP_ANIMATION_URL = '/three/model/fbx/Jump.fbx'
const WALK_SPEED = 3
const RUN_SPEED = 10
const TURN_AROUND_SPEED = 20
const JUMP_SPEED = 5
const GRAVITY = -9.81

const container = ref<HTMLDivElement>()


let player: THREE.Group | undefined
let mixer: THREE.AnimationMixer | undefined
let currentAction: THREE.AnimationAction | undefined
let idleAction: THREE.AnimationAction | undefined
let walkAction: THREE.AnimationAction | undefined
let runAction: THREE.AnimationAction | undefined
let jumpAction: THREE.AnimationAction | undefined
let animationFrameId = 0
let cameraDragPointerId: number | undefined
let previousCameraPointerX = 0
let previousCameraPointerY = 0
let playerPhysicsOffsetY = 0
let playerVerticalVelocity = 0//垂直速度
let playerGrounded = false
let jumpRequested = false
let isJumping = false
let jumpElapsed = 0//跳跃动作至少触发0.08秒

const clock = new THREE.Clock()
const pressedKeys = new Set<string>()
const worldUp = new THREE.Vector3(0, 1, 0)
const cameraForward = new THREE.Vector3()
const cameraRight = new THREE.Vector3()
const movementDirection = new THREE.Vector3()
const desiredMovement = new THREE.Vector3()
const playerDelta = new THREE.Vector3()
const previousPlayerPosition = new THREE.Vector3()
const cameraLookAtOffset = new THREE.Vector3(0, 1, 0)

onMounted(async () => {
    const initResult = initThree(container.value!, {
        position: { x: 0, y: 3.2, z: -7.8 },
        targetPosition: { x: 0, y: 0.2, z: 0 },
        initAnimate: false,
    })

    scene = initResult.scene
    camera = initResult.camera
    renderer = initResult.renderer
    controls = initResult.orbitControls
    controls.enabled = true//开启
    controls.enableDamping = true//开启阻尼
    controls.dampingFactor = 0.08//阻尼系数
    controls.enablePan = false//禁用右键平移
    controls.minDistance = 4//限制相机距离
    controls.maxDistance = 14
    controls.minPolarAngle = 0.35//垂直视角限制
    controls.maxPolarAngle = Math.PI / 2 + 0.1
    world = new RAPIER.World({ x: 0, y: GRAVITY, z: 0 })
    scene.background = new THREE.Color('#dbe7f3')
    scene.add(new THREE.AmbientLight('white', 1.5))

    addGround()
    addSphere()
    await loadPlayer()

    //补上按着shift移动orbitControl无法转视角的问题
    renderer.domElement.addEventListener('pointerdown', handleCameraPointerDown, true)
    window.addEventListener('pointermove', handleCameraPointerMove, true)
    window.addEventListener('pointerup', handleCameraPointerUp, true)
    window.addEventListener('pointercancel', handleCameraPointerUp, true)
    //键盘事件
    window.addEventListener('keydown', handleKeyDown)
    window.addEventListener('keyup', handleKeyUp)
    window.addEventListener('blur', clearPressedKeys)

    animate()
})
const addGround = () => {
    const groundMaterial = new THREE.MeshStandardMaterial({
        color: '#f1f5f9',
        roughness: 1,
        metalness: 0,
        polygonOffset: true,
        polygonOffsetFactor: 1,
        polygonOffsetUnits: 1,
    })

    const ground = new THREE.Mesh(
        new THREE.PlaneGeometry(120, 120),
        groundMaterial,
    )
    ground.rotation.x = -Math.PI / 2
    ground.position.y = 0.1
    ground.receiveShadow = true
    scene.add(ground)

    const grid = new THREE.GridHelper(120, 30, '#64748b', '#aebdca')
    grid.position.y = 0.1
    grid.material.transparent = true
    grid.material.opacity = 0.9
    grid.material.polygonOffset = true
    grid.material.polygonOffsetFactor = -1
    grid.material.polygonOffsetUnits = -1
    scene.add(grid)

    const bodyDesc = new RAPIER.RigidBodyDesc(RAPIER.RigidBodyType.Fixed)//rigid刚体，不变性
    const body = world.createRigidBody(bodyDesc)//刚体
    body.setTranslation({ x: 0, y: 0, z: 0 }, true)//位置移动，true为唤醒沉睡物体
    world.createCollider(RAPIER.ColliderDesc.cuboid(60, 0.1, 60), body)//外壳，碰撞体
}

const addSphere = () => {
    for (let i = 0; i < 100; i++) {
        const color = randomColor()
        const position = randomPosition()

        //Three
        const geo = new THREE.SphereGeometry(1)
        const mat = new THREE.MeshPhongMaterial({ color })
        const mesh = new THREE.Mesh(geo, mat)
        mesh.position.set(position.x, position.y, position.z)
        scene.add(mesh)

        //Rapier
        const bodyDesc = new RAPIER.RigidBodyDesc(RAPIER.RigidBodyType.Dynamic)
            .setLinearDamping(0.35)//移动阻力
            .setAngularDamping(0.2)//旋转阻力
        const body = world.createRigidBody(bodyDesc)
        body.setTranslation({ x: position.x, y: position.y, z: position.z }, true)
        world.createCollider(
            RAPIER.ColliderDesc
                .ball(1)
                .setMass(0.01)//质量
                .setFriction(0.1)//摩擦
                .setRestitution(0.15),//弹性
            body,
        )

        group.push({ mesh, body })
    }
}
//载入角色数据
const loadPlayer = async () => {
    const loader = new FBXLoader()
    const [playerFbx, walkFbx, idleFbx, runFbx, jumpFbx] = await Promise.all([
        loader.loadAsync(MODEL_URL),
        loader.loadAsync(WALK_ANIMATION_URL),
        loader.loadAsync(IDLE_ANIMATION_URL),
        loader.loadAsync(RUN_ANIMATION_URL),
        loader.loadAsync(JUMP_ANIMATION_URL),
    ])

    player = playerFbx
    player.position.set(0, 0.3, 0)
    player.scale.setScalar(0.02)
    player.traverse((object) => {
        if (!(object instanceof THREE.Mesh)) return
        object.castShadow = true
        object.receiveShadow = true
    })
    scene.add(player)
    setupPlayerPhysics()
    previousPlayerPosition.copy(player.position)

    mixer = new THREE.AnimationMixer(player)
    walkAction = createAction(walkFbx.animations[0])
    idleAction = createAction(idleFbx.animations[0])
    runAction = createAction(runFbx.animations[0])
    jumpAction = createAction(jumpFbx.animations[0])
    if (jumpAction) {
        jumpAction.timeScale = 0.5
        jumpAction.setLoop(THREE.LoopOnce, 1)
        jumpAction.clampWhenFinished = true
    }

    if (idleAction) {
        currentAction = idleAction
        currentAction.play()
    }

    controls.target.copy(player.position).add(cameraLookAtOffset)
    controls.update()
    updateCamera()
}

const setupPlayerPhysics = () => {
    if (!player) return

    const playerBounds = new THREE.Box3().setFromObject(player)
    const playerSize = playerBounds.getSize(new THREE.Vector3())//外接球
    const playerRadius = Math.max(Math.min(playerSize.x, playerSize.z) * 0.35)//水平半径
    const capsuleHalfHeight = playerSize.y * 0.5 - playerRadius //中间圆柱高度，胶囊=上半球+中间圆柱+下半球

    playerPhysicsOffsetY = playerBounds.min.y - player.position.y + playerSize.y * 0.5//模型中心坐标的偏移结果，原模型Y+该偏移=模型中心

    const bodyDesc = RAPIER.RigidBodyDesc
        .kinematicPositionBased()//位置运动
        .setTranslation(
            player.position.x,
            player.position.y + playerPhysicsOffsetY,
            player.position.z,
        )
    playerBody = world.createRigidBody(bodyDesc)

    const colliderDesc = RAPIER.ColliderDesc
        .capsule(capsuleHalfHeight, playerRadius)//胶囊体
        .setFriction(0)
        .setRestitution(0)
    playerCollider = world.createCollider(colliderDesc, playerBody)

    //计算工具
    characterController = world.createCharacterController(
        Math.max(playerRadius * 0.05, 0.01),//皮肤厚度
    )
    characterController.setUp({ x: 0, y: 1, z: 0 })
    characterController.setApplyImpulsesToDynamicBodies(true)//能推动dynamic
    characterController.setCharacterMass(70)//重量
    characterController.setSlideEnabled(true)//	滑动：前面有墙，角色沿着墙滑过去
    characterController.setMaxSlopeClimbAngle(THREE.MathUtils.degToRad(45))//最大爬坡角度
    characterController.enableAutostep(//自动上台阶
        Math.max(playerRadius * 0.2, 0.1),//低于这个高度的台阶不触发自动上台阶
        Math.max(playerRadius * 1.5, 0.1),//高于这个高度的台阶也上不去
        false,//只有在角色正在移动时才尝试上台阶
    )
    characterController.enableSnapToGround(
        Math.max(playerRadius * 0.5, 0.1),//角色在地面上方很近的距离内移动时，自动把角色"吸"到地面上
    )
}

const animate = () => {
    animationFrameId = requestAnimationFrame(animate)
    const delta = Math.min(clock.getDelta(), 0.05)
    world.step()//更新
    const nextAction = updatePlayer(delta)
    updateAction(nextAction)
    mixer?.update(delta)
    updateCamera()
    updateSphere()
    renderer.render(scene, camera)
}

const updateSphere = () => {
    group = group.filter((sphere) => {
        const mesh = sphere.mesh
        const body = sphere.body
        const position = body.translation()
        const rotation = body.rotation()
        mesh.position.set(position.x, position.y, position.z)
        mesh.quaternion.set(rotation.x, rotation.y, rotation.z, rotation.w)
        if (position.y < -40) {
            scene.remove(mesh)
            world.removeRigidBody(body)
            return false
        }
        return true
    })
}

const createAction = (clip: THREE.AnimationClip | undefined) => {
    if (!mixer || !clip) return undefined

    const action = mixer.clipAction(clip)
    action.setLoop(THREE.LoopRepeat, Infinity)
    action.clampWhenFinished = false
    return action
}



const updatePlayer = (delta: number) => {
    let nextAction: THREE.AnimationAction
    if (!player) return undefined

    // A 左转，D 右转。单独转向时也缓慢向前走，避免原地旋转。
    const forwardValue = getKey('KeyW') - getKey('KeyS')
    const strafeValue = getKey('KeyA') - getKey('KeyD')
    const moving = forwardValue !== 0 || strafeValue !== 0
    const running = pressedKeys.has('ShiftLeft') && moving
    const currentSpeed = running ? RUN_SPEED : WALK_SPEED

    if (moving) {
        camera.getWorldDirection(cameraForward)//拿到相机正前方的方向向量
        cameraForward.y = 0//前进方向水平
        cameraForward.normalize()
        cameraRight.crossVectors(worldUp, cameraForward).normalize()//叉乘算出相机的"右方向"
        movementDirection//移动方向
            .copy(cameraForward)
            .multiplyScalar(forwardValue)//判断前后
            .addScaledVector(cameraRight, strafeValue)//判断左右，相机右方向*旋转数
            .normalize()

        //旋转
        const targetRotationY = Math.atan2(//给定方向向量，算出从 Z 轴正方向到这个点的夹角
            movementDirection.x,
            movementDirection.z,
        )
        const rotationDelta = Math.atan2(//角色走最短路径转过去
            Math.sin(targetRotationY - player.rotation.y),
            Math.cos(targetRotationY - player.rotation.y),
        )
        const rotationStep = 1 - Math.exp(-TURN_AROUND_SPEED * delta)//每帧转多少（平滑系数），先快后慢，角色开始转得快，快到位时慢下来

        player.rotation.y += rotationDelta * rotationStep//角色水平转向，rotationDelta = 离目标方向还差多少，rotationStep = 这帧该转其中的多少比例（0~1 之间）
        player.rotation.z = THREE.MathUtils.damp(//角色身体倾斜
            player.rotation.z,
            -strafeValue * 0.06,
            8,
            delta,
        )

    }
    else {//WSAD全松开，身体倾斜回正
        player.rotation.z = THREE.MathUtils.damp(player.rotation.z, 0, 8, delta)//当前，目标，阻尼，帧间隔
    }

    if (playerBody && playerCollider && characterController) {
        world.timestep = delta
        if (jumpRequested && playerGrounded) {
            playerVerticalVelocity = JUMP_SPEED
            playerGrounded = false
            isJumping = true
            jumpElapsed = 0
            jumpRequested = false
        }
        if (playerGrounded && playerVerticalVelocity < 0) {
            playerVerticalVelocity = 0
        }
        playerVerticalVelocity += world.gravity.y * delta

        desiredMovement.set(//这一帧角色想往哪走、走多远打包成一个向量
            moving ? movementDirection.x * currentSpeed * delta : 0,//x
            playerVerticalVelocity * delta,//y
            moving ? movementDirection.z * currentSpeed * delta : 0,//z
        )

        characterController.computeColliderMovement(//把胶囊碰撞体 + 期望位移喂给控制器,结果存在内部缓冲区,不进行任何操作
            playerCollider,
            desiredMovement,
        )
        const correctedMovement = characterController.computedMovement()//取出修正后的位移
        const physicsPosition = playerBody.translation()//拿到胶囊体当前帧在世界坐标里的位置

        playerBody.setNextKinematicTranslation({//当前位置 + 修正位移 = 新位置
            x: physicsPosition.x + correctedMovement.x,
            y: physicsPosition.y + correctedMovement.y,
            z: physicsPosition.z + correctedMovement.z,
        })


        //更新模型位置
        const nextPhysicsPosition = playerBody.translation()
        player.position.set(
            nextPhysicsPosition.x,
            nextPhysicsPosition.y - playerPhysicsOffsetY,
            nextPhysicsPosition.z,
        )
        playerGrounded = characterController.computedGrounded()
        if (isJumping) {
            jumpElapsed += delta
        }
        if (playerGrounded && playerVerticalVelocity < 0) {
            playerVerticalVelocity = 0
        }
        if (isJumping && playerGrounded && playerVerticalVelocity <= 0 && jumpElapsed > 0.08) {
            isJumping = false
        }
    }
    //计算下一步状态
    if (isJumping) {
        nextAction = jumpAction!
    } else if (!moving) {
        nextAction = idleAction!
    } else if (running) {
        nextAction = runAction!
    } else {
        nextAction = walkAction!
    }
    return nextAction
}

// 动画渐变更新
const updateAction = (nextAction: THREE.AnimationAction | undefined) => {
    if (!nextAction || nextAction === currentAction) return

    nextAction.reset()
    nextAction.play()

    if (currentAction) {
        currentAction.crossFadeTo(nextAction, 0.18, false)
    }

    currentAction = nextAction
}

//更新相机
const updateCamera = () => {
    if (!player) return

    playerDelta.subVectors(player.position, previousPlayerPosition)//当前帧玩家位置 - 上一帧玩家位置 = 这一帧玩家移动了多少
    controls.target.add(playerDelta)
    previousPlayerPosition.copy(player.position)
    controls.update()
}


//------事件处理------//
//按着shift移动
const handleCameraPointerDown = (event: PointerEvent) => {
    if (event.button !== 0 || !event.shiftKey || !controls?.enabled) return

    cameraDragPointerId = event.pointerId
    previousCameraPointerX = event.clientX
    previousCameraPointerY = event.clientY
    renderer.domElement.setPointerCapture(event.pointerId)//强制把后续所有指针事件都锁定派发给 renderer.domElement（canvas），哪怕用户把鼠标拖到了浏览器外面、拖到了地址栏上
    event.preventDefault()
    event.stopImmediatePropagation()//不仅阻止事件继续传播，还阻止同一个元素上其他监听器执行，阻止OrbitControl重复执行
}

const handleCameraPointerMove = (event: PointerEvent) => {
    if (cameraDragPointerId !== event.pointerId) return

    //计算偏移量
    const elementHeight = renderer.domElement.clientHeight || 1
    const deltaX = event.clientX - previousCameraPointerX
    const deltaY = event.clientY - previousCameraPointerY

    controls.rotateLeft((Math.PI * 2 * deltaX) / elementHeight)
    controls.rotateUp((Math.PI * 2 * deltaY) / elementHeight)
    //更新当前位置
    previousCameraPointerX = event.clientX
    previousCameraPointerY = event.clientY
    event.preventDefault()
    event.stopImmediatePropagation()
}

const handleCameraPointerUp = (event: PointerEvent) => {
    if (cameraDragPointerId !== event.pointerId) return

    cameraDragPointerId = undefined
    if (renderer.domElement.hasPointerCapture(event.pointerId)) {
        renderer.domElement.releasePointerCapture(event.pointerId)//释放指针捕获
    }
    event.preventDefault()
    event.stopImmediatePropagation()
}

//键盘是否按下
const getKey = (code: string) => {
    return pressedKeys.has(code) ? 1 : 0
}

//键盘按下加入集合
const handleKeyDown = (event: KeyboardEvent) => {
    if (event.code === 'Space') {
        event.preventDefault()
        if (!event.repeat && !isJumping) {//长按
            jumpRequested = true
        }
        return
    }
    if (!['KeyW', 'KeyA', 'KeyS', 'KeyD', 'ShiftLeft'].includes(event.code)) return

    event.preventDefault()
    pressedKeys.add(event.code)
}

//键盘弹起移出集合
function handleKeyUp(event: KeyboardEvent) {
    if (event.code === 'Space') {
        event.preventDefault()
        return
    }

    if (!['KeyW', 'KeyA', 'KeyS', 'KeyD', 'ShiftLeft'].includes(event.code)) return

    event.preventDefault()
    pressedKeys.delete(event.code)
}

//清空集合
const clearPressedKeys = () => {
    pressedKeys.clear()
    jumpRequested = false
}

//------其他------//
const randomColor = () => {
    const r = Math.random()
    const g = Math.random()
    const b = Math.random()
    return new THREE.Color(r, g, b)
}

const randomPosition = () => {
    const x = -10 + Math.random() * 20
    const y = Math.random() * 30
    const z = -10 + Math.random() * 20
    return new THREE.Vector3(x, y, z)
}

onBeforeUnmount(() => {
    cancelAnimationFrame(animationFrameId)
    window.removeEventListener('keydown', handleKeyDown)
    window.removeEventListener('keyup', handleKeyUp)
    window.removeEventListener('blur', clearPressedKeys)
    renderer?.domElement.removeEventListener('pointerdown', handleCameraPointerDown, true)
    window.removeEventListener('pointermove', handleCameraPointerMove, true)
    window.removeEventListener('pointerup', handleCameraPointerUp, true)
    window.removeEventListener('pointercancel', handleCameraPointerUp, true)

    if (characterController) {
        world.removeCharacterController(characterController)
    }
    if (playerBody) {
        world.removeRigidBody(playerBody)
    }
    world?.free()
    controls?.dispose()
    renderer?.dispose()
    mixer?.stopAllAction()

    scene?.traverse((object) => {
        if (!(object instanceof THREE.Mesh)) return

        object.geometry.dispose()
        if (Array.isArray(object.material)) {
            object.material.forEach((material) => material.dispose())
        } else {
            object.material.dispose()
        }
    })
})
</script>
<style scoped>
.page-container {
    width: 100%;
    height: 100%;
}
</style>
