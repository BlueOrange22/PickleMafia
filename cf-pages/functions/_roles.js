export const ROLES = {
  MAFIA_A: {
    id: 'MAFIA_A',
    name: '🗡️ 라이벌 마피아 A',
    team: 'MAFIA_A',
    teamLabel: '라이벌 마피아 A',
    refreshSec: 2,
    skillId: 'CHAMELEON',
    skillLabel: '🎨 15초 색깔 위장',
    desc: 'AI 시민들 사이에서 AI인 척 연기하며 라이벌 마피아 B보다 오래 살아남아 단독 승리하세요!'
  },
  MAFIA_B: {
    id: 'MAFIA_B',
    name: '🗡️ 라이벌 마피아 B',
    team: 'MAFIA_B',
    teamLabel: '라이벌 마피아 B',
    refreshSec: 2,
    skillId: 'CHAMELEON',
    skillLabel: '🎨 15초 색깔 위장',
    desc: 'AI 시민들 사이에서 AI인 척 연기하며 라이벌 마피아 A를 추방시키고 단독 승리하세요!'
  },
  DODO: {
    id: 'DODO',
    name: '🐦 훼방꾼 도도새',
    team: 'DODO',
    teamLabel: '중립 도도새',
    refreshSec: 2,
    skillId: 'TAUNT',
    skillLabel: '🎭 수상한 척 어그로',
    desc: '마피아에게 암살당하지 않고, 광장 투표로 자신이 추방당하면 즉시 단독 승리!'
  }
};

export const ROLE_ORDER = ['MAFIA_A', 'MAFIA_B', 'DODO'];

export function getRoleMeta(roleId) {
  return ROLES[roleId] || ROLES.MAFIA_A;
}
