export const ROLES = {
  CHAMELEON_MAFIA: {
    id: 'CHAMELEON_MAFIA',
    name: '🎨 카멜레온 마피아',
    team: 'MAFIA',
    teamLabel: '마피아',
    refreshSec: 10,
    skillId: 'CHAMELEON',
    skillLabel: '🎨 색깔 위장 (15초)',
    desc: '15초간 다른 캐릭터 색깔로 위장해 상대 피클의 눈을 속입니다. (패널티: 피클 갱신 10초)'
  },
  INSPECTOR: {
    id: 'INSPECTOR',
    name: '🔍 감식관',
    team: 'CITIZEN',
    teamLabel: '시민',
    refreshSec: 10,
    skillId: 'INSPECT',
    skillLabel: '🔍 진실의 눈 감식',
    desc: '카멜레온 위장을 꿰뚫고 같은 방 대상의 진짜 색깔과 진영을 판별합니다. (패널티: 피클 갱신 10초)'
  },
  DOCTOR: {
    id: 'DOCTOR',
    name: '🩺 의사',
    team: 'CITIZEN',
    teamLabel: '시민',
    refreshSec: 5,
    skillId: 'PROTECT',
    skillLabel: '🩺 보호 & 흔적 감식',
    desc: '15초간 같은 방 아군을 보호하고 현장의 진짜 색깔 흔적을 확인합니다. (표준: 피클 갱신 5초)'
  },
  SCOUT: {
    id: 'SCOUT',
    name: '⚡ 정찰병',
    team: 'CITIZEN',
    teamLabel: '시민',
    refreshSec: 2,
    skillId: 'FAST_SCAN',
    skillLabel: '⚡ 초고속 벽 너머 스캔',
    desc: '특수 공격·감식은 없지만 2초 초고속 피클 시야로 가장 빠르게 동선을 추적합니다!'
  }
};

export const ROLE_ORDER = ['CHAMELEON_MAFIA', 'INSPECTOR', 'DOCTOR', 'SCOUT'];

export function getRoleMeta(roleId) {
  return ROLES[roleId] || ROLES.SCOUT;
}
